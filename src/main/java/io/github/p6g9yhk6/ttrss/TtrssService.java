package io.github.p6g9yhk6.ttrss;

import org.schabi.newpipe.extractor.StreamingService;
import org.schabi.newpipe.extractor.channel.ChannelExtractor;
import org.schabi.newpipe.extractor.channel.ChannelTabExtractor;
import org.schabi.newpipe.extractor.comments.CommentsExtractor;
import org.schabi.newpipe.extractor.exceptions.ExtractionException;
import org.schabi.newpipe.extractor.kiosk.KioskList;
import org.schabi.newpipe.extractor.linkhandler.LinkHandler;
import org.schabi.newpipe.extractor.linkhandler.LinkHandlerFactory;
import org.schabi.newpipe.extractor.linkhandler.ListLinkHandler;
import org.schabi.newpipe.extractor.linkhandler.ListLinkHandlerFactory;
import org.schabi.newpipe.extractor.linkhandler.SearchQueryHandler;
import org.schabi.newpipe.extractor.linkhandler.SearchQueryHandlerFactory;
import org.schabi.newpipe.extractor.playlist.PlaylistExtractor;
import org.schabi.newpipe.extractor.search.SearchExtractor;
import org.schabi.newpipe.extractor.stream.StreamExtractor;
import org.schabi.newpipe.extractor.subscription.SubscriptionExtractor;
import org.schabi.newpipe.extractor.suggestion.SuggestionExtractor;

import java.util.Collections;

/**
 * Tiny Tiny RSS as a PipePipe service: its channels hold the unread videos. The videos themselves
 * belong to PipePipe's own YouTube service, so there is nothing here to play, search or comment.
 */
final class TtrssService extends StreamingService {
    private final Library library;

    TtrssService(final int id, final Library library) {
        super(id, "Tiny Tiny RSS", Collections.singletonList(ServiceInfo.MediaCapability.VIDEO));
        this.library = library;
    }

    @Override
    public String getBaseUrl() {
        return "https://tt-rss.org";
    }

    @Override
    public ListLinkHandlerFactory getChannelLHFactory() {
        return new ChannelLinkHandlerFactory();
    }

    @Override
    public ChannelExtractor getChannelExtractor(final ListLinkHandler linkHandler) {
        return new TtrssChannelExtractor(this, linkHandler, library);
    }

    /** No "Import from": channels are synced, and PipePipe ignores its import button while nothing is typed. */
    @Override
    public SubscriptionExtractor getSubscriptionExtractor() {
        return null;
    }

    @Override
    public KioskList getKioskList() throws ExtractionException {
        final KioskList list = new KioskList(this);
        final UnreadLinkHandlerFactory links = new UnreadLinkHandlerFactory();
        try {
            list.addKioskEntry((service, url, id) ->
                    new UnreadKioskExtractor(service, links.fromId(id), id, library),
                    links, UnreadLinkHandlerFactory.ID);
        } catch (final Exception e) {
            throw new ExtractionException(e);
        }
        list.setDefaultKiosk(UnreadLinkHandlerFactory.ID);
        return list;
    }

    @Override
    public LinkHandlerFactory getStreamLHFactory() {
        return null;
    }

    @Override
    public ListLinkHandlerFactory getChannelTabLHFactory() {
        return null;
    }

    @Override
    public ListLinkHandlerFactory getPlaylistLHFactory() {
        return null;
    }

    @Override
    public SearchQueryHandlerFactory getSearchQHFactory() {
        return null;
    }

    @Override
    public ListLinkHandlerFactory getCommentsLHFactory() {
        return null;
    }

    @Override
    public SearchExtractor getSearchExtractor(final SearchQueryHandler queryHandler) {
        return null;
    }

    @Override
    public SuggestionExtractor getSuggestionExtractor() {
        return null;
    }

    @Override
    public ChannelTabExtractor getChannelTabExtractor(final ListLinkHandler linkHandler) throws ExtractionException {
        throw new TtrssException("Tiny Tiny RSS channels have no tabs");
    }

    @Override
    public PlaylistExtractor getPlaylistExtractor(final ListLinkHandler linkHandler) throws ExtractionException {
        throw new TtrssException("Tiny Tiny RSS has no playlists");
    }

    @Override
    public StreamExtractor getStreamExtractor(final LinkHandler linkHandler) throws ExtractionException {
        throw new TtrssException("Videos are played by the YouTube service");
    }

    @Override
    public CommentsExtractor getCommentsExtractor(final ListLinkHandler linkHandler) throws ExtractionException {
        throw new TtrssException("Tiny Tiny RSS has no comments");
    }
}
