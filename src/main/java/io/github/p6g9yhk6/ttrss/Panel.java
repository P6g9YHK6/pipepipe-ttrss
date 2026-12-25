package io.github.p6g9yhk6.ttrss;

import com.grack.nanojson.JsonArray;
import com.grack.nanojson.JsonObject;
import com.grack.nanojson.JsonWriter;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** What PipePipe's subscriptions panel holds: subscriptions of every service, and the channel groups. */
final class Panel {
    final Map<Long, Subscription> subscriptions = new LinkedHashMap<>();
    final List<Group> groups = new ArrayList<>();

    static final class Subscription {
        final long uid;
        final int serviceId;
        final String url;
        final String name;

        Subscription(final long uid, final int serviceId, final String url, final String name) {
            this.uid = uid;
            this.serviceId = serviceId;
            this.url = url;
            this.name = name;
        }
    }

    static final class Group {
        final long uid;
        final String name;
        final int order;
        /** Subscriptions, by uid. */
        final Set<Long> members = new LinkedHashSet<>();

        Group(final long uid, final String name, final int order) {
            this.uid = uid;
            this.name = name;
            this.order = order;
        }
    }

    static Panel read(final Database database) throws TtrssException {
        final Panel panel = new Panel();
        for (final String[] row : database.query("select uid, service_id, url, name from subscriptions"
                + " where url is not null order by uid")) {
            final long uid = Long.parseLong(row[0]);
            panel.subscriptions.put(uid, new Subscription(uid, Integer.parseInt(row[1]), row[2],
                    row[3] == null ? "" : row[3]));
        }
        final Map<Long, Group> groups = new LinkedHashMap<>();
        for (final String[] row : database.query("select uid, name, sort_order from feed_group order by uid")) {
            final Group group = new Group(Long.parseLong(row[0]), row[1], Integer.parseInt(row[2]));
            groups.put(group.uid, group);
            panel.groups.add(group);
        }
        for (final String[] row : database.query("select group_id, subscription_id from feed_group_subscription_join")) {
            final Group group = groups.get(Long.parseLong(row[0]));
            if (group != null) {
                group.members.add(Long.parseLong(row[1]));
            }
        }
        return panel;
    }

    /** The format of PipePipe's own export, so that "Import from, Previous export" can read it. */
    String export() {
        final JsonArray all = new JsonArray();
        for (final Subscription subscription : subscriptions.values()) {
            final JsonObject o = new JsonObject();
            o.put("service_id", subscription.serviceId);
            o.put("url", subscription.url);
            o.put("name", subscription.name);
            all.add(o);
        }
        // PipePipe has no export for groups and skips this part
        final JsonArray allGroups = new JsonArray();
        for (final Group group : groups) {
            final JsonArray members = new JsonArray();
            for (final long uid : group.members) {
                if (subscriptions.containsKey(uid)) {
                    members.add(subscriptions.get(uid).url);
                }
            }
            final JsonObject o = new JsonObject();
            o.put("name", group.name);
            o.put("subscriptions", members);
            allGroups.add(o);
        }
        final JsonObject export = new JsonObject();
        export.put("app_version", "pipepipe-ttrss");
        export.put("app_version_int", 0);
        export.put("subscriptions", all);
        export.put("groups", allGroups);
        return JsonWriter.string(export);
    }
}
