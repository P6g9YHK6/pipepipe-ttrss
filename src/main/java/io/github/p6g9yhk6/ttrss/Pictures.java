package io.github.p6g9yhk6.ttrss;

import com.grack.nanojson.JsonObject;
import com.grack.nanojson.JsonParser;
import com.grack.nanojson.JsonParserException;
import com.grack.nanojson.JsonWriter;

import org.schabi.newpipe.extractor.exceptions.ExtractionException;
import org.schabi.newpipe.extractor.plugin.PluginPreferences;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** The pictures of the channels. A feed has none, so each is asked from YouTube once and remembered. */
final class Pictures {
    /** Not a setting, stored next to them. */
    static final String KNOWN = "channel_pictures";
    /** At once, so that watched videos do not have to wait. Writing them starts the next round. */
    private static final int BATCH = 10;

    interface Source {
        String picture(String channel) throws IOException, ExtractionException;
    }

    private final int serviceId;
    private final PluginPreferences preferences;
    private final Database database;
    private final Source source;
    /** Not asked again until PipePipe is started again. */
    private final Set<String> failed = new HashSet<>();

    Pictures(final int serviceId, final PluginPreferences preferences, final Database database, final Source source) {
        this.serviceId = serviceId;
        this.preferences = preferences;
        this.database = database;
        this.source = source;
    }

    /** @return the address of the picture, null while it is not known */
    static String of(final PluginPreferences preferences, final String channel) {
        final String url = read(preferences).getString(channel, "");
        return url.isEmpty() ? null : url;
    }

    /** Fills in missing pictures in the subscriptions panel. */
    void run() throws IOException, ExtractionException {
        if (!database.ready()) {
            return;
        }
        final JsonObject known = read(preferences);
        final List<String> changes = new ArrayList<>();
        IOException offline = null;
        int asked = 0;
        for (final String[] row : database.query("select uid, url from subscriptions where service_id = " + serviceId
                + " and (avatar_url is null or avatar_url = '') order by uid")) {
            final String channel = YouTube.channelOfSubscription(row[1]);
            if (channel == null || failed.contains(channel)) {
                continue;
            }
            if (!known.has(channel)) {
                if (asked++ == BATCH) {
                    break;
                }
                try {
                    known.put(channel, source.picture(channel));
                } catch (final IOException e) {
                    offline = e;
                    break;
                } catch (final ExtractionException | RuntimeException e) {
                    // a closed channel, for example: not worth a message
                    failed.add(channel);
                    continue;
                }
            }
            final String url = known.getString(channel, "");
            if (!url.isEmpty()) {
                changes.add("update subscriptions set avatar_url = " + Database.quote(url) + " where uid = " + row[0]);
            }
        }
        if (asked > 0) {
            preferences.putString(KNOWN, JsonWriter.string(known));
        }
        if (!changes.isEmpty()) {
            database.write(changes);
        }
        if (offline != null) {
            throw offline;
        }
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
