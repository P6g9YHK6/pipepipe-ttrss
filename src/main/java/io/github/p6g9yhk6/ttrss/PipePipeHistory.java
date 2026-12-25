package io.github.p6g9yhk6.ttrss;

import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteException;

import org.schabi.newpipe.extractor.ServiceList;

import java.io.File;
import java.util.HashMap;
import java.util.Map;

/** Reads PipePipe's own database, there is no plugin interface for the history. Never writes to it. */
final class PipePipeHistory implements History {
    /**
     * The furthest saved position counts, also when parts were skipped. A video without a length
     * (live) only counts when marked as watched by hand, which PipePipe stores as zero views.
     */
    private static final String WATCHED = "select s.url, state.progress_time,"
            + " (select max(h.access_date) from stream_history h where h.stream_id = s.uid),"
            + " (select sub.url from feed f join subscriptions sub on sub.uid = f.subscription_id"
            + "  where f.stream_id = s.uid and sub.service_id = ? limit 1)"
            + " from stream_state state join streams s on s.uid = state.stream_id"
            + " where s.service_id = ? and ("
            + "  (s.duration > 0 and state.progress_time >= s.duration * 10 * ?)"
            + "  or (s.duration <= 0 and exists (select 1 from stream_history h"
            + "      where h.stream_id = s.uid and h.repeat_count = 0)))";

    private final File database;
    private final int serviceId;

    PipePipeHistory(final File database, final int serviceId) {
        this.database = database;
        this.serviceId = serviceId;
    }

    @Override
    public Map<String, Watched> watched(final int percent) throws TtrssException {
        final Map<String, Watched> watched = new HashMap<>();
        // numbers and no bound arguments: Android binds those as text, which is never equal to a number
        final String query = WATCHED.replaceFirst("\\?", "" + serviceId)
                .replaceFirst("\\?", "" + ServiceList.YouTube.getServiceId())
                .replaceFirst("\\?", "" + percent);
        try (SQLiteDatabase db = SQLiteDatabase.openDatabase(database.getPath(), null, SQLiteDatabase.OPEN_READONLY);
             Cursor row = db.rawQuery(query, null)) {
            while (row.moveToNext()) {
                final String id = YouTube.videoId(row.getString(0));
                if (id != null) {
                    final String subscription = row.getString(3);
                    watched.put(id, new Watched(row.getLong(2) + ":" + row.getLong(1),
                            subscription == null ? null : YouTube.channelOfSubscription(subscription)));
                }
            }
        } catch (final SQLiteException e) {
            throw new TtrssException("This PipePipe version stores its history in another way: "
                    + "videos are not marked as read until the plugin is updated", e);
        }
        return watched;
    }
}
