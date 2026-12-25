package io.github.p6g9yhk6.ttrss;

import org.schabi.newpipe.extractor.Page;
import org.schabi.newpipe.extractor.StreamingService;
import org.schabi.newpipe.extractor.channel.ChannelExtractor;
import org.schabi.newpipe.extractor.downloader.Downloader;
import org.schabi.newpipe.extractor.exceptions.ExtractionException;
import org.schabi.newpipe.extractor.linkhandler.ListLinkHandler;
import org.schabi.newpipe.extractor.stream.StreamInfoItem;

import java.io.IOException;
import java.util.List;

import javax.annotation.Nonnull;

/** A YouTube channel in Tiny Tiny RSS, holding its unread videos only. */
final class TtrssChannelExtractor extends ChannelExtractor {
    private final Library library;
    private Library.Channel channel;
    private List<Article> unread;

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
        return VideoItem.page(unread);
    }

    @Override
    public InfoItemsPage<StreamInfoItem> getPage(final Page page) {
        return InfoItemsPage.emptyPage();
    }

    @Override
    public String getAvatarUrl() {
        return null;
    }

    @Override
    public long getSubscriberCount() {
        return UNKNOWN_SUBSCRIBER_COUNT;
    }

    @Override
    public String getDescription() {
        return "Unread videos in Tiny Tiny RSS";
    }
}
