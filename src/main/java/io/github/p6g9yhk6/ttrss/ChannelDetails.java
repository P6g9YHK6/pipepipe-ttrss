package io.github.p6g9yhk6.ttrss;

import com.grack.nanojson.JsonObject;
import com.grack.nanojson.JsonParser;
import com.grack.nanojson.JsonParserException;
import com.grack.nanojson.JsonWriter;

import org.schabi.newpipe.extractor.channel.ChannelExtractor;
import org.schabi.newpipe.extractor.exceptions.AntiBotException;
import org.schabi.newpipe.extractor.exceptions.ExtractionException;
import org.schabi.newpipe.extractor.plugin.PluginPreferences;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.LongSupplier;

/** Pictures and subscriber counts. A feed has neither, so they are asked from YouTube and remembered for a week. */
final class ChannelDetails {
    /** Not a setting, stored next to them. */
    static final String KNOWN = "channel_details";
    /** At once, so that watched videos do not have to wait. */
    private static final int BATCH = 10;
    private static final long WEEK = 7 * 24 * 3600;

    interface Source {
        Details details(String channel) throws IOException, ExtractionException;
    }

    static final class Details {
        /** Null while it is not known. */
        final String picture;
        /** {@link ChannelExtractor#UNKNOWN_SUBSCRIBER_COUNT} when hidden or not known. */
        final long subscribers;

        Details(final String picture, final long subscribers) {
            this.picture = picture;
            this.subscribers = subscribers;
        }
    }

    private final int serviceId;
    private final PluginPreferences preferences;
    private final Database database;
    private final Source source;
    private final LongSupplier clock;
    /** Not asked again until PipePipe is started again. */
    private final Set<String> failed = new HashSet<>();

    /** @param clock seconds since 1970 */
    ChannelDetails(final int serviceId, final PluginPreferences preferences, final Database database,
                   final Source source, final LongSupplier clock) {
        this.serviceId = serviceId;
        this.preferences = preferences;
        this.database = database;
        this.source = source;
        this.clock = clock;
    }

    static Details of(final PluginPreferences preferences, final String channel) {
        return details(read(preferences).getObject(channel, new JsonObject()));
    }

    private static Details details(final JsonObject stored) {
        return new Details(stored.getString("picture"),
                stored.getLong("subscribers", ChannelExtractor.UNKNOWN_SUBSCRIBER_COUNT));
    }

    /**
     * Fills in the subscriptions panel.
     *
     * @return whether there are more channels to ask for
     */
    boolean run() throws IOException, ExtractionException {
        if (!database.ready()) {
            return false;
        }
        final JsonObject known = read(preferences);
        final List<String> changes = new ArrayList<>();
        IOException offline = null;
        int asked = 0;
        boolean more = false;
        final Set<String> subscribed = new HashSet<>();
        // new channels first, the others only get newer numbers
        for (final String[] row : database.query("select uid, url, coalesce(avatar_url, ''),"
                + " coalesce(subscriber_count, -1) from subscriptions where service_id = " + serviceId
                + " order by coalesce(avatar_url, '') != '', uid")) {
            final String channel = YouTube.channelOfSubscription(row[1]);
            if (channel == null) {
                continue;
            }
            subscribed.add(channel);
            final JsonObject stored = known.getObject(channel);
            final boolean old = stored == null || stored.getLong("asked") < clock.getAsLong() - WEEK;
            final boolean wanted = old && !failed.contains(channel);
            if (wanted && asked == BATCH) {
                more = true;
            } else if (wanted && offline == null) {
                asked++;
                try {
                    final Details found = source.details(channel);
                    known.put(channel, JsonObject.builder().value("picture", found.picture)
                            .value("subscribers", found.subscribers).value("asked", clock.getAsLong()).done());
                } catch (final IOException e) {
                    offline = e;
                } catch (final AntiBotException e) {
                    // too many questions for now, the channel itself is fine
                    offline = new IOException("YouTube wants a pause", e);
                } catch (final ExtractionException | RuntimeException e) {
                    // a closed channel, for example: not worth a message
                    failed.add(channel);
                }
            }
            if (!known.has(channel)) {
                continue;
            }
            final Details details = details(known.getObject(channel));
            if (!row[2].equals(details.picture) || !row[3].equals(String.valueOf(details.subscribers))) {
                changes.add("update subscriptions set avatar_url = " + Database.quote(details.picture)
                        + ", subscriber_count = " + details.subscribers + " where uid = " + row[0]);
            }
        }
        // what is no longer subscribed to
        final boolean forgot = known.keySet().retainAll(subscribed);
        if (asked > 0 || forgot) {
            preferences.putString(KNOWN, JsonWriter.string(known));
        }
        if (!changes.isEmpty()) {
            database.write(changes);
        }
        if (offline != null) {
            throw offline;
        }
        return more;
    }

    private static JsonObject read(final PluginPreferences preferences) {
        final String stored = preferences.getString(KNOWN);
        try {
            return stored == null ? new JsonObject() : JsonParser.object().from(stored);
        } catch (final JsonParserException e) {
            return new JsonObject();
        }
    }
}
