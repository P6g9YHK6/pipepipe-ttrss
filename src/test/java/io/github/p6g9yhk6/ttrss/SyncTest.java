package io.github.p6g9yhk6.ttrss;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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
    private Library library;

    /** A new process: nothing is known but what is stored. */
    @BeforeEach
    void restart() {
        library = new Library(preferences, server,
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
    void aFailureIsNotRetriedAtEveryChangeInPipePipe() throws Exception {
        server.down = true;
        assertThrows(IOException.class, () -> sync.run());
        final int calls = server.calls.size();
        server.down = false;
        sync.run();
        assertEquals(calls, server.calls.size());
        sync.now();
        assertEquals("Anna's, Bea", database.text(NAMES));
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
        sync.now();
        assertEquals("Anna's, Bea", database.text(NAMES));
    }

    private static String id(final int n) {
        return "UC" + String.format("%022d", n);
    }

    private void subscribe(final int uid, final int service, final int channel) {
        database.run("insert into subscriptions values (" + uid + ", " + service + ", 'https://www.youtube.com/channel/"
                + id(channel) + (service == PLUGIN ? "#ttrss" : "") + "', 'C', null, 0, null, 0)");
    }

    /** Six channels, all synced. */
    private void manyChannels() throws Exception {
        server = new FakeServer();
        for (int i = 1; i <= 6; i++) {
            server.feed(i, "C" + i, FEED + id(i), 0);
        }
        syncAgain();
    }

    private void unsubscribe(final String... names) {
        for (final String name : names) {
            database.run("delete from subscriptions where name = '" + name + "'");
        }
    }

    @Test
    void youTubeSubscriptionsMoveToTinyTinyRss() throws Exception {
        subscribe(50, 0, 1);
        subscribe(51, 0, 2);
        server.feed(9, "Known", FEED + id(2), 0);
        sync.run();
        assertEquals("0", database.text("select count(*) from subscriptions where service_id = 0"));
        assertEquals("Anna's, Bea, Known, New 4", database.text(NAMES));
        assertEquals(5, server.feeds.size());
        assertTrue(backups.get(0).contains(id(1)));
    }

    @Test
    void pastVideosOfAMovedChannelAreRead() throws Exception {
        subscribe(50, 0, 1);
        sync.run();
        assertEquals(List.of(1030), server.read);
        assertEquals(1, library.unread().size());
    }

    @Test
    void pastVideosAreReadWhenTheServerLoadsThemLater() throws Exception {
        server.slow = true;
        subscribe(50, 0, 1);
        sync.run();
        assertEquals(List.of(), server.read);
        server.load(103);
        restart();
        assertEquals(1, library.unread().size());
        assertEquals(List.of(1030), server.read);
    }

    @Test
    void unreadVideosOfAKnownChannelStayUnread() throws Exception {
        server.feed(9, "Known", FEED + id(2), 1).article(90, 9, "https://www.youtube.com/watch?v=knownvideo1");
        subscribe(50, 0, 2);
        sync.run();
        assertEquals(List.of(), server.read);
    }

    @Test
    void aRefusedChannelStaysWithYouTubeAndIsNotTriedAllTheTime() throws Exception {
        server.refuseFeeds = true;
        subscribe(50, 0, 1);
        final TtrssException e = assertThrows(TtrssException.class, () -> sync.run());
        assertTrue(e.getMessage().contains("404"), e.getMessage());
        assertEquals("1", database.text("select count(*) from subscriptions where service_id = 0"));
        assertEquals("Anna's, Bea", database.text(NAMES));
        final int calls = server.calls.size();
        sync.run();
        assertEquals(calls, server.calls.size());
    }

    @Test
    void anEmptyTinyTinyRssIsFilled() throws Exception {
        server = new FakeServer();
        restart();
        subscribe(50, 0, 1);
        sync.run();
        assertEquals("New 0", database.text(NAMES));
    }

    @Test
    void unsubscribingDeletesTheFeed() throws Exception {
        manyChannels();
        unsubscribe("C1", "C2", "C3");
        sync.run();
        assertEquals("C4, C5, C6", database.text(NAMES));
        assertEquals(3, server.feeds.size());
    }

    @Test
    void theLastChannelCanBeUnsubscribed() throws Exception {
        server = new FakeServer().feed(1, "C1", FEED + id(1), 0).category(5, "One", 0, 1);
        syncAgain();
        unsubscribe("C1");
        sync.run();
        assertEquals(0, server.feeds.size());
        assertEquals("", database.text(GROUPS));
    }

    @Test
    void manyMissingChannelsComeBack() throws Exception {
        manyChannels();
        unsubscribe("C1", "C2", "C3", "C4");
        assertThrows(TtrssException.class, () -> sync.run());
        assertEquals(6, server.feeds.size());
        assertEquals("C1, C2, C3, C4, C5, C6", database.text(NAMES));
        assertFalse(server.calls.contains("unsubscribeFeed"));
    }

    @Test
    void anEmptiedPanelComesBack() throws Exception {
        sync.run();
        database.run("delete from subscriptions");
        assertThrows(TtrssException.class, () -> sync.run());
        assertEquals("Anna's, Bea", database.text(NAMES));
        assertFalse(server.calls.contains("unsubscribeFeed"));
    }

    @Test
    void nothingIsDeletedWithoutKnowingTheLastSync() throws Exception {
        manyChannels();
        unsubscribe("C1");
        preferences.putString(Sync.SYNCED, null);
        syncAgain();
        assertEquals(6, server.feeds.size());
        assertEquals("C1, C2, C3, C4, C5, C6", database.text(NAMES));
    }

    @Test
    void anUnsubscribeCanBeTakenBack() throws Exception {
        manyChannels();
        unsubscribe("C1");
        sync.run();
        subscribe(80, PLUGIN, 1);
        sync.run();
        assertEquals(6, server.feeds.size());
        assertEquals("6", database.text("select count(*) from subscriptions"));
    }

    @Test
    void anUnsubscribeWhileOfflineIsSentLater() throws Exception {
        manyChannels();
        unsubscribe("C1");
        server.down = true;
        assertThrows(IOException.class, () -> sync.run());
        server.down = false;
        sync.now();
        assertEquals(5, server.feeds.size());
        assertEquals("C2, C3, C4, C5, C6", database.text(NAMES));
    }

    @Test
    void anUnknownPipePipeChangesNothingAnywhere() throws Exception {
        manyChannels();
        unsubscribe("C1");
        subscribe(50, 0, 9);
        database.unknown = true;
        final int calls = server.calls.size();
        assertThrows(TtrssException.class, () -> sync.run());
        assertEquals(calls, server.calls.size());
    }

    @Test
    void newChannelsGoToTheChosenCategory() throws Exception {
        server.category(5, "PipePipe", 0);
        preferences.with("category", " pipepipe ");
        subscribe(50, 0, 1);
        sync.run();
        assertEquals("PipePipe|New 3", database.text(GROUPS));
    }

    @Test
    void aMissingCategoryIsReportedAndTheChannelStillAdded() throws Exception {
        preferences.with("category", "Nope");
        subscribe(50, 0, 1);
        final TtrssException e = assertThrows(TtrssException.class, () -> sync.run());
        assertTrue(e.getMessage().contains("Nope"), e.getMessage());
        assertEquals("Anna's, Bea, New 3", database.text(NAMES));
    }

    @Test
    void syncingNowDoesNotWait() throws Exception {
        assertFalse(sync.workedBefore());
        assertEquals(2, sync.now());
        assertTrue(sync.workedBefore());
        server.feed(4, "Cleo", FEED + "UCc", 0);
        assertEquals(3, sync.now());
    }
}
