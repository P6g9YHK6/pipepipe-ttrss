package io.github.p6g9yhk6.ttrss;

import org.schabi.newpipe.extractor.Page;
import org.schabi.newpipe.extractor.StreamingService;
import org.schabi.newpipe.extractor.channel.ChannelExtractor;
import org.schabi.newpipe.extractor.downloader.Downloader;
import org.schabi.newpipe.extractor.exceptions.ExtractionException;
import org.schabi.newpipe.extractor.linkhandler.ListLinkHandler;
import org.schabi.newpipe.extractor.stream.StreamInfoItem;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import javax.annotation.Nonnull;

/** A YouTube channel in Tiny Tiny RSS: unread videos, then read ones, then the older ones of YouTube. */
final class TtrssChannelExtractor extends ChannelExtractor {
    private final Library library;
    private Library.Channel channel;
    private List<Article> unread;
    private List<Article> read;

    TtrssChannelExtractor(final StreamingService service, final ListLinkHandler linkHandler, final Library library) {
        super(service, linkHandler);
        this.library = library;
    }

    /**
     * Everything is loaded here and not in {@link #getInitialPage()}: PipePipe takes an error there
     * for "no videos" and would empty the channel in What's New whenever the server is unreachable.
     */
    @Override
    public void onFetchPage(@Nonnull final Downloader downloader) throws IOException, ExtractionException {
        channel = library.channel(getLinkHandler().getId());
        unread = library.unread(channel);
        read = library.read(channel, unread);
    }

    @Nonnull
    @Override
    public String getName() {
        assertPageFetched();
        return channel.title;
    }

    @Nonnull
    @Override
    public InfoItemsPage<StreamInfoItem> getInitialPage() {
        assertPageFetched();
        final List<String> listed = new ArrayList<>();
        for (final Article article : unread) {
            listed.add(YouTube.videoId(article.link));
        }
        for (final Article article : read) {
            listed.add(YouTube.videoId(article.link));
        }
        return VideoItem.page(unread, read, YouTubeSource.start(listed));
    }

    @Override
    public InfoItemsPage<StreamInfoItem> getPage(final Page page) throws IOException, ExtractionException {
        return YouTubeSource.videos(getLinkHandler().getId(), page);
    }

    @Override
    public String getAvatarUrl() {
        assertPageFetched();
        return library.details(channel).picture;
    }

    @Override
    public long getSubscriberCount() {
        assertPageFetched();
        return library.details(channel).subscribers;
    }

    @Override
    public String getDescription() {
        return "From Tiny Tiny RSS, unread videos first";
    }
}
