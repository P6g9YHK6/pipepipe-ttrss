package io.github.p6g9yhk6.ttrss;

import org.schabi.newpipe.extractor.exceptions.ExtractionException;
import org.schabi.newpipe.extractor.StreamingService;
import org.schabi.newpipe.extractor.subscription.SubscriptionExtractor;
import org.schabi.newpipe.extractor.subscription.SubscriptionItem;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** "Import from" in the subscriptions panel: subscribes to every YouTube channel of Tiny Tiny RSS. */
final class TtrssSubscriptionExtractor extends SubscriptionExtractor {
    private final Library library;

    TtrssSubscriptionExtractor(final StreamingService service, final Library library) {
        super(service, Collections.singletonList(ContentSource.CHANNEL_URL));
        this.library = library;
    }

    @Override
    public String getRelatedUrl() {
        return null;
    }

    /** PipePipe insists on some text being typed, the server is the one in the plugin settings. */
    @Override
    public List<SubscriptionItem> fromChannelUrl(final String ignored) throws IOException, ExtractionException {
        final List<SubscriptionItem> items = new ArrayList<>();
        for (final Library.Channel channel : library.channels().values()) {
            items.add(new SubscriptionItem(service.getServiceId(), YouTube.subscription(channel.id), channel.title));
        }
        return items;
    }
}
