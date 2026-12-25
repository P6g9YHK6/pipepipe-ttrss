package io.github.p6g9yhk6.ttrss;

import com.grack.nanojson.JsonObject;
import com.grack.nanojson.JsonParser;
import com.grack.nanojson.JsonParserException;
import com.grack.nanojson.JsonWriter;

import org.schabi.newpipe.extractor.plugin.PluginPreferences;

import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/**
 * Channels the plugin added to Tiny Tiny RSS whose past videos are not marked as read yet. The
 * server can take a while to load them, so this is stored next to the settings.
 */
final class Newcomers {
    static final String ADDED = "added_channels";
    /** A channel without any past video stays on the list for this long. */
    private static final long KEPT_SECONDS = TimeUnit.DAYS.toSeconds(7);

    private final PluginPreferences preferences;

    Newcomers(final PluginPreferences preferences) {
        this.preferences = preferences;
    }

    synchronized Set<String> channels() {
        return new HashSet<>(read().keySet());
    }

    /** @return when the channel was added in seconds since 1970, 0 when there is nothing left to do for it */
    synchronized long added(final String channel) {
        return read().getLong(channel, 0);
    }

    synchronized void add(final String channel) {
        final JsonObject added = read();
        added.put(channel, now());
        write(added);
    }

    synchronized void remove(final String channel) {
        final JsonObject added = read();
        if (added.remove(channel) != null) {
            write(added);
        }
    }

    private JsonObject read() {
        final String stored = preferences.getString(ADDED);
        if (stored == null) {
            return new JsonObject();
        }
        try {
            final JsonObject added = JsonParser.object().from(stored);
            final long oldest = now() - KEPT_SECONDS;
            added.keySet().removeIf(channel -> added.getLong(channel, 0) < oldest);
            return added;
        } catch (final JsonParserException e) {
            return new JsonObject();
        }
    }

    private void write(final JsonObject added) {
        preferences.putString(ADDED, JsonWriter.string(added));
    }

    private static long now() {
        return System.currentTimeMillis() / 1000;
    }
}
