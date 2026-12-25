package io.github.p6g9yhk6.ttrss;

import org.schabi.newpipe.extractor.ServiceList;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/** Reads the watch history and saved positions of PipePipe. */
final class PipePipeHistory implements History {
    private final Database database;
    private final int serviceId;

    PipePipeHistory(final Database database, final int serviceId) {
        this.database = database;
        this.serviceId = serviceId;
    }

    /**
     * The furthest saved position counts, also when parts were skipped. A video without a length
     * (live) only counts when marked as watched by hand, which PipePipe stores as zero views.
     */
    @Override
    public Map<String, Watched> watched(final int percent) throws TtrssException {
        if (!database.ready()) {
            return Collections.emptyMap();
        }
        final Map<String, Watched> watched = new HashMap<>();
        for (final String[] row : database.query("select s.url, state.progress_time,"
                + " (select max(h.access_date) from stream_history h where h.stream_id = s.uid),"
                + " (select sub.url from feed f join subscriptions sub on sub.uid = f.subscription_id"
                + "  where f.stream_id = s.uid and sub.service_id = " + serviceId + " limit 1)"
                + " from stream_state state join streams s on s.uid = state.stream_id"
                + " where s.service_id = " + ServiceList.YouTube.getServiceId() + " and ("
                + "  (s.duration > 0 and state.progress_time >= s.duration * 10 * " + percent + ")"
                + "  or (s.duration <= 0 and exists (select 1 from stream_history h"
                + "      where h.stream_id = s.uid and h.repeat_count = 0)))")) {
            final String id = YouTube.videoId(row[0]);
            if (id != null) {
                watched.put(id, new Watched(row[2] + ":" + row[1],
                        row[3] == null ? null : YouTube.channelOfSubscription(row[3])));
            }
        }
        return watched;
    }
}
