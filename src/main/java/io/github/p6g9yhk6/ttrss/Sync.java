package io.github.p6g9yhk6.ttrss;

import com.grack.nanojson.JsonArray;
import com.grack.nanojson.JsonParser;
import com.grack.nanojson.JsonParserException;
import com.grack.nanojson.JsonWriter;

import org.schabi.newpipe.extractor.ServiceList;
import org.schabi.newpipe.extractor.exceptions.ExtractionException;
import org.schabi.newpipe.extractor.plugin.PluginPreferences;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Keeps PipePipe's subscriptions and channel groups the same as in Tiny Tiny RSS: one subscription
 * per YouTube channel, one group per category that has any. Subscriptions of other services are
 * left alone, but not the groups they are in.
 *
 * <p>Tiny Tiny RSS decides, with two exceptions: a channel subscribed to in PipePipe since the
 * last sync is added there, and one unsubscribed from is removed there.</p>
 */
final class Sync {
    /** The channels of the last sync. Not a setting, stored next to them. */
    static final String SYNCED = "synced_channels";
    private static final long PAUSE_MS = 5 * 60_000;
    /** After a failure, PipePipe writing to its database (as it does during playback) is no reason to try again. */
    private static final long RETRY_MS = 60_000;
    /** More at once is a restored backup or lost data, not somebody tapping "Unsubscribe". */
    private static final int MOST_AT_ONCE = 3;
    /** After as many refused channels in a row, the server has a problem and not the channels. */
    private static final int MOST_REFUSED = 3;

    interface Backup {
        void save(String export) throws IOException;
    }

    private final int serviceId;
    private final PluginPreferences preferences;
    private final Database database;
    private final Library library;
    private final Backup backup;
    private long lastSync;
    /** The channels in PipePipe after the last sync, null when it failed. */
    private Set<String> seen;
    /** When the last sync failed half way, 0 when it did not. */
    private long failedAt;
    /** Channels Tiny Tiny RSS did not take. They stay with YouTube until PipePipe starts again. */
    private final Set<String> refused = new HashSet<>();

    Sync(final int serviceId, final PluginPreferences preferences, final Database database,
         final Library library, final Backup backup) {
        this.serviceId = serviceId;
        this.preferences = preferences;
        this.database = database;
        this.library = library;
        this.backup = backup;
    }

    /** @return whether it ever worked, so that being offline is nothing to report */
    boolean workedBefore() {
        return synced() != null;
    }

    /** Syncs even when the last time was just now. @return the number of channels in PipePipe */
    synchronized int now() throws IOException, ExtractionException {
        seen = null;
        failedAt = 0;
        run();
        return channels(Panel.read(database)).size();
    }

    /** Asks the server only when the last time is a while ago, or subscriptions changed in PipePipe. */
    synchronized void run() throws IOException, ExtractionException {
        if (!library.configured() || !database.ready()) {
            return;
        }
        // before the server is changed too
        database.checkVersion();
        final Panel panel = Panel.read(database);
        final Set<String> local = channels(panel).keySet();
        final Set<String> wanted = youTubeChannels(panel);
        wanted.removeAll(refused);
        final long now = System.nanoTime() / 1_000_000;
        if (wanted.isEmpty() && local.equals(seen) && now - lastSync < PAUSE_MS
                || failedAt != 0 && now - failedAt < RETRY_MS) {
            return;
        }
        seen = null;
        try {
            sync(panel, local, wanted, now);
        } finally {
            failedAt = seen == null ? Math.max(now, 1) : 0;
        }
    }

    private void sync(final Panel panel, final Set<String> local, final Set<String> wanted, final long now)
            throws IOException, ExtractionException {
        final Set<String> synced = synced();
        Map<String, Library.Channel> channels = library.currentChannels();
        if (channels.isEmpty() && (synced == null ? wanted.isEmpty() : !synced.isEmpty())) {
            // rather a wrong user or a new server than every channel gone
            seen = local;
            lastSync = now;
            return;
        }

        final List<String> problems = new ArrayList<>();
        boolean changed = false;
        if (synced != null) {
            wanted.addAll(subscribedAgain(local, synced, channels.keySet()));
            changed = removeUnsubscribed(local, synced, wanted, channels, problems);
        }
        wanted.removeAll(channels.keySet());
        final Set<String> added = add(wanted, problems);
        if (changed || !added.isEmpty()) {
            channels = library.currentChannels();
        }
        if (!channels.isEmpty() || synced != null) {
            mirror(panel, channels, library.categories(), synced == null);
        }

        // what was there or is there now: one that could not be written must not look unsubscribed later
        final Set<String> after = channels(Panel.read(database)).keySet();
        final Set<String> done = new LinkedHashSet<>(local);
        done.retainAll(channels.keySet());
        done.addAll(after);
        remember(done);
        seen = after;
        lastSync = now;

        library.load(added);
        library.settleNewcomers();
        if (!problems.isEmpty()) {
            throw new TtrssException(String.join(". ", problems));
        }
    }

    /** Subscriptions of this plugin that are new: somebody took back an "Unsubscribe". */
    private static Set<String> subscribedAgain(final Set<String> local, final Set<String> synced,
                                               final Set<String> onServer) {
        final Set<String> again = new LinkedHashSet<>(local);
        again.removeAll(synced);
        again.removeAll(onServer);
        return again.size() > MOST_AT_ONCE ? new LinkedHashSet<>() : again;
    }

    /** Deletes the feeds of channels unsubscribed from in PipePipe. The others come back with the mirror. */
    private boolean removeUnsubscribed(final Set<String> local, final Set<String> synced, final Set<String> wanted,
                                       final Map<String, Library.Channel> channels, final List<String> problems)
            throws IOException, ExtractionException {
        final Set<String> gone = new LinkedHashSet<>(synced);
        gone.removeAll(local);
        final boolean suspicious = gone.size() > MOST_AT_ONCE || (local.isEmpty() && synced.size() > 1);
        gone.removeAll(wanted);
        gone.retainAll(channels.keySet());
        if (gone.isEmpty()) {
            return false;
        }
        if (suspicious) {
            problems.add(gone.size() + " channels disappeared from PipePipe at once and were brought back."
                    + " To unsubscribe from many, use Tiny Tiny RSS");
            return false;
        }
        for (final String channel : gone) {
            library.remove(channels.get(channel));
        }
        return true;
    }

    /** @return the channels Tiny Tiny RSS took */
    private Set<String> add(final Set<String> wanted, final List<String> problems)
            throws IOException, ExtractionException {
        final Set<String> added = new LinkedHashSet<>();
        if (wanted.isEmpty()) {
            return added;
        }
        int category = 0;
        try {
            category = library.categoryForNew();
        } catch (final TtrssException e) {
            problems.add(e.getMessage());
        }
        int inARow = 0;
        int failed = 0;
        String reason = "";
        for (final String channel : wanted) {
            if (inARow == MOST_REFUSED) {
                refused.add(channel);
                failed++;
                continue;
            }
            try {
                library.add(channel, category);
                added.add(channel);
                inARow = 0;
            } catch (final TtrssException e) {
                refused.add(channel);
                failed++;
                inARow++;
                reason = e.getMessage();
            }
        }
        if (failed > 0) {
            problems.add(failed + (failed == 1 ? " channel" : " channels")
                    + " could not be added to Tiny Tiny RSS (" + reason + ")");
        }
        return added;
    }

    private static String youTubeChannel(final Panel.Subscription subscription) {
        return subscription.serviceId == ServiceList.YouTube.getServiceId()
                ? YouTube.channelOfPage(subscription.url) : null;
    }

    private static Set<String> youTubeChannels(final Panel panel) {
        final Set<String> channels = new LinkedHashSet<>();
        for (final Panel.Subscription subscription : panel.subscriptions.values()) {
            final String channel = youTubeChannel(subscription);
            if (channel != null) {
                channels.add(channel);
            }
        }
        return channels;
    }

    private void mirror(final Panel panel, final Map<String, Library.Channel> channels,
                        final List<Category> categories, final boolean first) throws IOException, TtrssException {
        final List<String> changes = new ArrayList<>();
        final List<String> removals = new ArrayList<>();
        final Map<String, Panel.Subscription> present = channels(panel);
        for (final Library.Channel channel : channels.values()) {
            final Panel.Subscription subscription = present.get(channel.id);
            if (subscription == null) {
                changes.add("insert or ignore into subscriptions"
                        + " (service_id, url, name, subscriber_count, notification_mode) values (" + serviceId + ", "
                        + Database.quote(YouTube.subscription(channel.id)) + ", " + Database.quote(channel.title)
                        + ", -1, 0)");
            } else if (!subscription.name.equals(channel.title)) {
                changes.add("update subscriptions set name = " + Database.quote(channel.title)
                        + " where uid = " + subscription.uid);
            }
        }
        for (final Panel.Subscription subscription : panel.subscriptions.values()) {
            final String youTube = youTubeChannel(subscription);
            if (subscription.serviceId == serviceId
                    ? !channels.containsKey(String.valueOf(YouTube.channelOfSubscription(subscription.url)))
                    : youTube != null && channels.containsKey(youTube)) {
                removals.add("delete from subscriptions where uid = " + subscription.uid);
            }
        }
        mirrorGroups(panel, members(channels, categories), changes, removals);

        if (changes.isEmpty() && removals.isEmpty()) {
            return;
        }
        if (first || !removals.isEmpty()) {
            backup.save(panel.export());
        }
        removals.addAll(changes);
        database.write(removals);
    }

    /** @return the channels of each group in the order of Tiny Tiny RSS; categories of the same name are one group */
    private static Map<String, Set<String>> members(final Map<String, Library.Channel> channels,
                                                    final List<Category> categories) {
        final Map<String, Set<String>> members = new LinkedHashMap<>();
        for (final Category category : categories) {
            for (final Library.Channel channel : channels.values()) {
                for (final Feed feed : channel.feeds) {
                    if (feed.categoryId == category.id) {
                        members.computeIfAbsent(category.title, title -> new LinkedHashSet<>()).add(channel.id);
                    }
                }
            }
        }
        return members;
    }

    private void mirrorGroups(final Panel panel, final Map<String, Set<String>> wanted,
                              final List<String> changes, final List<String> removals) {
        final Map<String, Panel.Group> present = new HashMap<>();
        for (final Panel.Group group : panel.groups) {
            if (!wanted.containsKey(group.name) || present.putIfAbsent(group.name, group) != null) {
                removals.add("delete from feed_group where uid = " + group.uid);
            }
        }
        int order = 0;
        for (final Map.Entry<String, Set<String>> entry : wanted.entrySet()) {
            final Panel.Group group = present.get(entry.getKey());
            final Set<String> missing = new LinkedHashSet<>(entry.getValue());
            if (group == null) {
                changes.add("insert into feed_group (name, icon_id, sort_order) values ("
                        + Database.quote(entry.getKey()) + ", 0, " + order + ")");
            } else {
                if (group.order != order) {
                    changes.add("update feed_group set sort_order = " + order + " where uid = " + group.uid);
                }
                for (final long uid : group.members) {
                    final Panel.Subscription member = panel.subscriptions.get(uid);
                    final String channel = member == null || member.serviceId != serviceId ? null
                            : YouTube.channelOfSubscription(member.url);
                    if (channel == null || !missing.remove(channel)) {
                        removals.add("delete from feed_group_subscription_join where group_id = " + group.uid
                                + " and subscription_id = " + uid);
                    }
                }
            }
            for (final String channel : missing) {
                changes.add("insert or ignore into feed_group_subscription_join (group_id, subscription_id)"
                        + " select g.uid, s.uid from feed_group g, subscriptions s where g.name = "
                        + Database.quote(entry.getKey()) + " and s.service_id = " + serviceId
                        + " and s.url = " + Database.quote(YouTube.subscription(channel)));
            }
            order++;
        }
    }

    private Map<String, Panel.Subscription> channels(final Panel panel) {
        final Map<String, Panel.Subscription> channels = new LinkedHashMap<>();
        for (final Panel.Subscription subscription : panel.subscriptions.values()) {
            final String channel = subscription.serviceId == serviceId
                    ? YouTube.channelOfSubscription(subscription.url) : null;
            if (channel != null) {
                channels.put(channel, subscription);
            }
        }
        return channels;
    }

    /** @return null before the first sync */
    private Set<String> synced() {
        final String stored = preferences.getString(SYNCED);
        if (stored == null) {
            return null;
        }
        final Set<String> channels = new LinkedHashSet<>();
        try {
            for (final Object channel : JsonParser.array().from(stored)) {
                channels.add(String.valueOf(channel));
            }
        } catch (final JsonParserException e) {
            return null;
        }
        return channels;
    }

    private void remember(final Set<String> channels) {
        if (!channels.equals(synced())) {
            preferences.putString(SYNCED, JsonWriter.string(new JsonArray(channels)));
        }
    }
}
