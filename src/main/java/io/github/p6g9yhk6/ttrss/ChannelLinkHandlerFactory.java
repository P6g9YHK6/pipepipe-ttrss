package io.github.p6g9yhk6.ttrss;

import org.schabi.newpipe.extractor.exceptions.ParsingException;
import org.schabi.newpipe.extractor.linkhandler.ListLinkHandlerFactory;
import org.schabi.newpipe.extractor.search.filter.FilterItem;

import java.util.List;

/** Subscription addresses, see {@link YouTube#subscription}. */
final class ChannelLinkHandlerFactory extends ListLinkHandlerFactory {
    @Override
    public String getId(final String url) throws ParsingException {
        final String channel = YouTube.channelOfSubscription(url);
        if (channel == null) {
            throw new ParsingException("Not a Tiny Tiny RSS channel: " + url);
        }
        return channel;
    }

    @Override
    public String getUrl(final String id, final List<FilterItem> contentFilter, final List<FilterItem> sortFilter) {
        return YouTube.subscription(id);
    }

    @Override
    public boolean onAcceptUrl(final String url) {
        return YouTube.channelOfSubscription(url) != null;
    }
}
