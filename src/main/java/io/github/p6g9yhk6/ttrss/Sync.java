package io.github.p6g9yhk6.ttrss;

import com.grack.nanojson.JsonArray;
import com.grack.nanojson.JsonParser;
import com.grack.nanojson.JsonParserException;
import com.grack.nanojson.JsonWriter;

import org.schabi.newpipe.extractor.exceptions.ExtractionException;
import org.schabi.newpipe.extractor.plugin.PluginPreferences;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Keeps PipePipe's subscriptions and channel groups the same as in Tiny Tiny RSS: one subscription
 * per YouTube channel, one group per category that has any. Subscriptions of other services are
 * left alone, but not the groups they are in.
 */
final class Sync {
    /** The channels of the last sync. Not a setting, stored next to them. */
    static final String SYNCED = "synced_channels";
    private static final long PAUSE_MS = 5 * 60_000;

    interface Backup {
        void save(String export) throws IOException;
    }

    private final int serviceId;
    private final PluginPreferences preferences;
    private final Database database;
    private final Library library;
    private final Backup backup;
    private long lastSync = Long.MIN_VALUE;

    Sync(final int serviceId, final PluginPreferences preferences, final Database database,
         final Library library, final Backup backup) {
        this.serviceId = serviceId;
        this.preferences = preferences;
        this.database = database;
        this.library = library;
        this.backup = backup;
    }

    /** Asks the server only when the last time is a while ago, or subscriptions changed in PipePipe. */
    void run() throws IOException, ExtractionException {
        if (!library.configured() || !database.ready()) {
            return;
        }
        final Panel panel = Panel.read(database);
        final long now = System.nanoTime() / 1_000_000;
        final Set<String> synced = synced();
        if (lastSync != Long.MIN_VALUE && now - lastSync < PAUSE_MS && channels(panel).keySet().equals(synced)) {
            return;
        }
        final Map<String, Library.Channel> channels = library.channels();
        if (channels.isEmpty()) {
            // nothing to show for it: rather a wrong user or a new server than every channel gone
            return;
        }
        mirror(panel, channels, library.categories(), synced == null);
        remember(channels.keySet());
        lastSync = now;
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
            if (subscription.serviceId == serviceId
                    && !channels.containsKey(String.valueOf(YouTube.channelOfSubscription(subscription.url)))) {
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
