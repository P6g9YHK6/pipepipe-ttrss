package io.github.p6g9yhk6.ttrss;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.schabi.newpipe.extractor.InfoItem;
import org.schabi.newpipe.extractor.NewPipe;
import org.schabi.newpipe.extractor.StreamingService.LinkType;
import org.schabi.newpipe.extractor.channel.ChannelInfo;
import org.schabi.newpipe.extractor.downloader.CancellableCall;
import org.schabi.newpipe.extractor.downloader.Downloader;
import org.schabi.newpipe.extractor.downloader.Request;
import org.schabi.newpipe.extractor.downloader.Response;
import org.schabi.newpipe.extractor.kiosk.KioskExtractor;
import org.schabi.newpipe.extractor.stream.StreamInfoItem;

import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Goes through the same calls as PipePipe. */
class TtrssServiceTest {
    private static final int ID = 4711;
    private static final String SUBSCRIPTION = "https://www.youtube.com/channel/UCa#ttrss";

    private final FakeServer server = new FakeServer()
            .feed(1, "Channel A", "https://www.youtube.com/feeds/videos.xml?channel_id=UCa", 2)
            .article(10, 1, "https://www.youtube.com/watch?v=jNQXAC9IVRw")
            .article(11, 1, "https://www.youtube.com/shorts/abcdefghijk");
    private final Map<String, History.Watched> history = new HashMap<>();
    private final FakePreferences preferences = new FakePreferences()
            .with("url", "https://rss.example.org").with("user", "me").with("password", "p");
    private final TtrssService service = new TtrssService(ID, new Library(preferences, server, new ReadMarks(preferences, percent -> history)));

    @BeforeEach
    void setUp() {
        NewPipe.init(new Downloader() {
            @Override
            public Response execute(final Request request) throws IOException {
                throw new IOException("only the Tiny Tiny RSS server may be asked");
            }

            @Override
            public CancellableCall executeAsync(final Request request, final AsyncCallback callback) {
                throw new UnsupportedOperationException();
            }
        });
    }

    @Test
    void subscriptionsOpen() throws Exception {
        final ChannelInfo info = ChannelInfo.getInfo(service, SUBSCRIPTION);
        assertEquals("Channel A", info.getName());
        assertEquals(SUBSCRIPTION, info.getUrl());
        assertEquals(List.of(), info.getErrors());
        assertEquals(2, info.getRelatedItems().size());
    }

    @Test
    void videosBelongToYouTube() throws Exception {
        final StreamInfoItem video = ChannelInfo.getInfo(service, SUBSCRIPTION).getRelatedItems().get(0);
        assertEquals(0, video.getServiceId());
        assertEquals("https://www.youtube.com/watch?v=jNQXAC9IVRw", video.getUrl());
        assertEquals("Article 10", video.getName());
        assertEquals("Author 1", video.getUploaderName());
        assertEquals(1_700_000_010L, video.getUploadDate().offsetDateTime().toEpochSecond());
        assertTrue(video.getUploadDate().isApproximation());
        assertTrue(ChannelInfo.getInfo(service, SUBSCRIPTION).getRelatedItems().get(1).isShortFormContent());
    }

    @Test
    void aWatchedVideoIsReadAndMovesBehindTheUnreadOnes() throws Exception {
        history.put("jNQXAC9IVRw", new History.Watched("1:16000", null));
        final ChannelInfo info = ChannelInfo.getInfo(service, SUBSCRIPTION);
        assertEquals(List.of(10), server.read);
        assertEquals(2, info.getRelatedItems().size());
        assertNotNull(info.getRelatedItems().get(0).getUploadDate());
        // PipePipe puts every video with an exact date in What's New
        final StreamInfoItem read = info.getRelatedItems().get(1);
        assertEquals("Article 10", read.getName());
        assertNull(read.getUploadDate());
        assertTrue(read.getTextualUploadDate().contains("2023"), read.getTextualUploadDate());
        // the older videos of YouTube come next, without these two
        assertEquals(2, info.getNextPage().getIds().size());
    }

    @Test
    void anUnreachableServerFailsTheChannel() {
        server.down = true;
        assertThrows(IOException.class, () -> ChannelInfo.getInfo(service, SUBSCRIPTION));
    }

    @Test
    void theServicePageListsUnreadVideos() throws Exception {
        final KioskExtractor<?> kiosk = service.getKioskList().getDefaultKioskExtractor();
        kiosk.fetchPage();
        final List<? extends InfoItem> items = kiosk.getInitialPage().getItems();
        assertEquals(2, items.size());
    }

    @Test
    void sharedYouTubeLinksAreNotTaken() throws Exception {
        assertEquals(LinkType.NONE, service.getLinkTypeByUrl("https://www.youtube.com/watch?v=jNQXAC9IVRw"));
        assertEquals(LinkType.NONE, service.getLinkTypeByUrl("https://www.youtube.com/channel/UCa"));
        assertEquals(LinkType.CHANNEL, service.getLinkTypeByUrl(SUBSCRIPTION));
    }
}
