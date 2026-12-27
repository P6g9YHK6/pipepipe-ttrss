package io.github.p6g9yhk6.ttrss;

import com.grack.nanojson.JsonObject;
import com.grack.nanojson.JsonParser;
import com.grack.nanojson.JsonParserException;
import com.grack.nanojson.JsonWriter;

import org.schabi.newpipe.extractor.exceptions.ExtractionException;
import org.schabi.newpipe.extractor.plugin.PluginPreferences;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Marks articles as read once their video was watched far enough.
 *
 * <p>There is no list of marks waiting to be sent: PipePipe's history is that list. Only the
 * viewings already sent are remembered, so what could not be sent is found again later, and an
 * article set back to unread in Tiny Tiny RSS stays unread until its video is watched again.</p>
 */
final class ReadMarks {
    /** Not a setting, stored next to them. */
    static final String SENT = "sent_viewings";
    static final int DEFAULT_PERCENT = 80;
    /** A refresh asks for every channel in a row: the history is read once for them all. */
    private static final long HISTORY_KEPT_MS = 3_000;

    private final PluginPreferences preferences;
    private final History history;
    private Map<String, History.Watched> watched;
    private long watchedRead;
    private JsonObject sent;

    ReadMarks(final PluginPreferences preferences, final History history) {
        this.preferences = preferences;
        this.history = history;
    }

    /** Marks the articles whose video was watched since the last time, and returns the others. */
    List<Article> markWatched(final TtrssClient client, final List<Article> unread)
            throws IOException, ExtractionException {
        final Map<String, History.Watched> watchedNow;
        try {
            watchedNow = watched(HISTORY_KEPT_MS);
        } catch (final TtrssException e) {
            // reported by send(), the videos are still worth showing
            return unread;
        }
        final List<Article> left = new ArrayList<>();
        final List<Integer> read = new ArrayList<>();
        final Map<String, String> viewings = new HashMap<>();
        for (final Article article : unread) {
            final String video = YouTube.videoId(article.link);
            final History.Watched viewing = video == null ? null : watchedNow.get(video);
            if (viewing == null || isSent(video, viewing)) {
                left.add(article);
            } else {
                read.add(article.id);
                viewings.put(video, viewing.viewing);
            }
        }
        if (!read.isEmpty()) {
            client.markRead(read);
            remember(viewings, watchedNow);
        }
        return left;
    }

    /** Marks what was watched in What's New just now. Asks the server only when there is something to mark. */
    void send(final Library library) throws IOException, ExtractionException {
        final Map<String, String> viewings = new HashMap<>();
        final Set<String> channels = new LinkedHashSet<>();
        final Map<String, History.Watched> watchedNow = watched(0);
        for (final Map.Entry<String, History.Watched> entry : watchedNow.entrySet()) {
            final History.Watched viewing = entry.getValue();
            // without a channel it is unknown where to look: the next refresh finds it, if it is there
            if (viewing.channel != null && !isSent(entry.getKey(), viewing)) {
                viewings.put(entry.getKey(), viewing.viewing);
                channels.add(viewing.channel);
            }
        }
        if (channels.isEmpty()) {
            return;
        }
        final Map<String, Library.Channel> known = library.channels();
        for (final String channel : channels) {
            if (known.containsKey(channel)) {
                library.unread(known.get(channel));
            }
        }
        // also those that were read elsewhere already
        remember(viewings, watchedNow);
    }

    private synchronized Map<String, History.Watched> watched(final long keptMs) throws TtrssException {
        final long now = System.nanoTime() / 1_000_000;
        if (watched == null || now - watchedRead >= keptMs) {
            watched = history.watched(percent());
            watchedRead = now;
        }
        return watched;
    }

    private int percent() {
        try {
            return Integer.parseInt(preferences.getString("percent"));
        } catch (final NumberFormatException e) {
            return DEFAULT_PERCENT;
        }
    }

    private synchronized boolean isSent(final String video, final History.Watched viewing) {
        return viewing.viewing.equals(sent().getString(video));
    }

    /** @param watchedNow what is in the history: the others no longer need to be known */
    private synchronized void remember(final Map<String, String> viewings,
                                       final Map<String, History.Watched> watchedNow) {
        boolean changed = sent().keySet().removeIf(video -> !watchedNow.containsKey(video));
        for (final Map.Entry<String, String> viewing : viewings.entrySet()) {
            changed |= !viewing.getValue().equals(sent().put(viewing.getKey(), viewing.getValue()));
        }
        if (changed) {
            preferences.putString(SENT, JsonWriter.string(sent()));
        }
    }

    private JsonObject sent() {
        if (sent == null) {
            final String stored = preferences.getString(SENT);
            try {
                sent = stored == null ? new JsonObject() : JsonParser.object().from(stored);
            } catch (final JsonParserException e) {
                sent = new JsonObject();
            }
        }
        return sent;
    }
}
