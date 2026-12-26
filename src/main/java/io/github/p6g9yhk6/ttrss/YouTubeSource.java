package io.github.p6g9yhk6.ttrss;

import org.schabi.newpipe.extractor.ListExtractor;
import org.schabi.newpipe.extractor.ListExtractor.InfoItemsPage;
import org.schabi.newpipe.extractor.Page;
import org.schabi.newpipe.extractor.ServiceList;
import org.schabi.newpipe.extractor.channel.ChannelExtractor;
import org.schabi.newpipe.extractor.exceptions.ExtractionException;
import org.schabi.newpipe.extractor.playlist.PlaylistExtractor;
import org.schabi.newpipe.extractor.stream.StreamInfoItem;
import org.schabi.newpipe.extractor.stream.StreamType;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** What Tiny Tiny RSS does not have, from PipePipe's own YouTube service: older videos and pictures. */
final class YouTubeSource {
    private static final String START = "ttrss:youtube";

    private YouTubeSource() { }

    private static ListExtractor<StreamInfoItem> extractor(final String channel) throws ExtractionException {
        final String page = YouTube.page(channel);
        return channel.startsWith("playlist/") ? ServiceList.YouTube.getPlaylistExtractor(page)
                : ServiceList.YouTube.getChannelExtractor(page);
    }

    /** @return the page that follows the videos of Tiny Tiny RSS */
    static Page start(final List<String> alreadyListed) {
        return new Page(START, null, new ArrayList<>(alreadyListed), null, null);
    }

    static InfoItemsPage<StreamInfoItem> videos(final String channel, final Page page)
            throws IOException, ExtractionException {
        final ListExtractor<StreamInfoItem> extractor = extractor(channel);
        final InfoItemsPage<StreamInfoItem> found;
        if (START.equals(page.getUrl())) {
            extractor.fetchPage();
            found = extractor.getInitialPage();
        } else {
            found = extractor.getPage(page);
        }
        final List<String> listed = START.equals(page.getUrl()) ? page.getIds() : new ArrayList<>();
        final List<StreamInfoItem> videos = new ArrayList<>();
        for (final StreamInfoItem video : found.getItems()) {
            // PipePipe adds running streams to What's New, date or not
            if (!listed.contains(YouTube.videoId(video.getUrl())) && video.getStreamType() != StreamType.LIVE_STREAM) {
                // without an exact date, the video stays out of What's New
                video.setUploadDate(null);
                videos.add(video);
            }
        }
        return new InfoItemsPage<>(videos, found.getNextPage(), found.getErrors());
    }

    /** @return the address of the channel's picture, empty when it has none */
    static String picture(final String channel) throws IOException, ExtractionException {
        final ListExtractor<StreamInfoItem> extractor = extractor(channel);
        extractor.fetchPage();
        final String url = extractor instanceof ChannelExtractor ? ((ChannelExtractor) extractor).getAvatarUrl()
                : ((PlaylistExtractor) extractor).getThumbnailUrl();
        return url == null ? "" : url;
    }
}
