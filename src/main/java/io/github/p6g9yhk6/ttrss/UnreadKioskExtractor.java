package io.github.p6g9yhk6.ttrss;

import org.schabi.newpipe.extractor.Page;
import org.schabi.newpipe.extractor.StreamingService;
import org.schabi.newpipe.extractor.downloader.Downloader;
import org.schabi.newpipe.extractor.exceptions.ExtractionException;
import org.schabi.newpipe.extractor.kiosk.KioskExtractor;
import org.schabi.newpipe.extractor.linkhandler.ListLinkHandler;
import org.schabi.newpipe.extractor.stream.StreamInfoItem;

import java.io.IOException;
import java.util.List;

import javax.annotation.Nonnull;

/** What PipePipe opens when this service is picked in the menu: all unread videos. */
final class UnreadKioskExtractor extends KioskExtractor<StreamInfoItem> {
    private final Library library;
    private List<Article> unread;

    UnreadKioskExtractor(final StreamingService service, final ListLinkHandler linkHandler,
                         final String id, final Library library) {
        super(service, linkHandler, id);
        this.library = library;
    }

    @Override
    public void onFetchPage(@Nonnull final Downloader downloader) throws IOException, ExtractionException {
        unread = library.unread();
    }

    @Nonnull
    @Override
    public String getName() {
        return "Unread videos";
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
}
