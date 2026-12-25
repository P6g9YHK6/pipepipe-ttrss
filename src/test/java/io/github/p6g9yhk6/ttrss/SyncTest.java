package io.github.p6g9yhk6.ttrss;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.grack.nanojson.JsonObject;
import com.grack.nanojson.JsonParser;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

class SyncTest {
    private static final int PLUGIN = 4711;
    private static final String FEED = "https://www.youtube.com/feeds/videos.xml?channel_id=";
    private static final String NAMES =
            "select name from subscriptions where service_id = " + PLUGIN + " order by name";
    private static final String GROUPS = "select g.name, s.name from feed_group g"
            + " left join feed_group_subscription_join j on j.group_id = g.uid"
            + " left join subscriptions s on s.uid = j.subscription_id order by g.sort_order, s.name";

    private FakeServer server = new FakeServer().feed(1, "Anna's", FEED + "UCa", 0).feed(2, "Bea", FEED + "UCb", 0)
            .feed(3, "Blog", "https://example.org/feed", 0);
    private final FakePreferences preferences = new FakePreferences()
            .with("url", "https://rss.example.org").with("user", "me").with("password", "p");
    private final TestDatabase database = new TestDatabase();
    private final List<String> backups = new ArrayList<>();
    private Sync sync;

    /** A new process: nothing is known but what is stored. */
    @BeforeEach
    void restart() {
        final Library library = new Library(preferences, server,
                new ReadMarks(preferences, percent -> Collections.emptyMap()));
        sync = new Sync(PLUGIN, preferences, database, library, backups::add);
    }

    private void syncAgain() throws Exception {
        restart();
        sync.run();
    }

    @Test
    void everyChannelBecomesASubscriptionInItsGroup() throws Exception {
        server.category(5, "Later", 2, 2).category(6, "It's first", 1, 1).category(7, "Only blogs", 0, 3);
        sync.run();
        assertEquals("Anna's, Bea", database.text(NAMES));
        assertEquals("It's first|Anna's, Later|Bea", database.text(GROUPS));
        assertEquals("https://www.youtube.com/channel/UCa#ttrss",
                database.text("select url from subscriptions where name = 'Anna''s'"));
    }

    @Test
    void nothingIsWrittenWhenNothingChanged() throws Exception {
        server.category(5, "One", 0, 1, 2);
        sync.run();
        syncAgain();
        assertEquals(1, database.writes);
        assertEquals(1, backups.size());
    }

    @Test
    void theServerIsAskedAgainOnlyAfterAWhile() throws Exception {
        sync.run();
        final int calls = server.calls.size();
        sync.run();
        assertEquals(calls, server.calls.size());
    }

    @Test
    void changesInTinyTinyRssAreFollowed() throws Exception {
        server.category(5, "One", 0, 1).category(6, "Two", 1, 2);
        sync.run();
        server = new FakeServer().feed(1, "Anna renamed", FEED + "UCa", 0).feed(4, "Cleo", FEED + "UCc", 0)
                .category(6, "Two", 0, 1).category(5, "One", 1, 4);
        syncAgain();
        assertEquals("Anna renamed, Cleo", database.text(NAMES));
        assertEquals("Two|Anna renamed, One|Cleo", database.text(GROUPS));
        assertTrue(backups.get(1).contains("Bea"));
    }

    @Test
    void otherServicesKeepTheirSubscriptionsButNotTheirGroups() throws Exception {
        database.run("insert into subscriptions values (1, 1, 'https://soundcloud.com/x', 'Cloud', null, 0, null, 0)",
                "insert into feed_group values (1, 'Mine', 3, 0)", "insert into feed_group values (2, 'One', 9, 1)",
                "insert into feed_group_subscription_join values (1, 1)",
                "insert into feed_group_subscription_join values (2, 1)");
        server.category(5, "One", 0, 1);
        sync.run();
        assertEquals("Cloud", database.text("select name from subscriptions where service_id = 1"));
        assertEquals("One|Anna's", database.text(GROUPS));
        assertEquals("9", database.text("select icon_id from feed_group"));
        final JsonObject backup = JsonParser.object().from(backups.get(0));
        assertEquals("https://soundcloud.com/x", backup.getArray("subscriptions").getObject(0).getString("url"));
        final JsonObject mine = backup.getArray("groups").getObject(0);
        assertEquals("Mine", mine.getString("name"));
        assertEquals("https://soundcloud.com/x", mine.getArray("subscriptions").getString(0));
    }

    @Test
    void categoriesWithTheSameNameAreOneGroup() throws Exception {
        server.category(5, "One", 0, 1).category(6, "One", 1, 2);
        sync.run();
        assertEquals("One|Anna's, One|Bea", database.text(GROUPS));
        assertEquals("1", database.text("select count(*) from feed_group"));
    }

    @Test
    void nothingIsRemovedWhenTheServerFailsOrIsEmpty() throws Exception {
        server.category(5, "One", 0, 1, 2);
        sync.run();
        restart();
        server.down = true;
        assertThrows(IOException.class, () -> sync.run());
        server = new FakeServer();
        syncAgain();
        assertEquals("Anna's, Bea", database.text(NAMES));
        assertEquals(1, database.writes);
    }

    @Test
    void nothingHappensBeforeSettingsAndDatabaseAreThere() throws Exception {
        database.ready = false;
        sync.run();
        database.ready = true;
        preferences.with("password", "");
        sync.run();
        assertEquals(List.of(), server.calls);
        assertEquals(0, database.writes);
    }

    @Test
    void aRefusedWriteIsTriedAgain() throws Exception {
        database.refuse = true;
        assertThrows(TtrssException.class, () -> sync.run());
        database.refuse = false;
        sync.run();
        assertEquals("Anna's, Bea", database.text(NAMES));
    }
}
