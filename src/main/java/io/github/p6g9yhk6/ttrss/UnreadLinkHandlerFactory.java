package io.github.p6g9yhk6.ttrss;

import org.schabi.newpipe.extractor.linkhandler.ListLinkHandlerFactory;
import org.schabi.newpipe.extractor.search.filter.FilterItem;

import java.util.List;

/** The address of the one page of this service, only used inside PipePipe. */
final class UnreadLinkHandlerFactory extends ListLinkHandlerFactory {
    /** PipePipe shows it as "Unread videos". */
    static final String ID = "Unread_videos";
    private static final String URL = "https://tt-rss.org/#unread";

    @Override
    public String getId(final String url) {
        return ID;
    }

    @Override
    public String getUrl(final String id, final List<FilterItem> contentFilter, final List<FilterItem> sortFilter) {
        return URL;
    }

    @Override
    public boolean onAcceptUrl(final String url) {
        return URL.equals(url);
    }
}
