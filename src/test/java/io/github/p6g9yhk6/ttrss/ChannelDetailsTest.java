package io.github.p6g9yhk6.ttrss;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.schabi.newpipe.extractor.exceptions.AntiBotException;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

class ChannelDetailsTest {
    private static final int PLUGIN = 4711;
    private final TestDatabase database = new TestDatabase();
    private final FakePreferences preferences = new FakePreferences();
    private final List<String> asked = new ArrayList<>();
    private boolean offline;
    private boolean blocked;
    private long now = 1_800_000_000L;
    private long subscribers = 1200;
    private final ChannelDetails details = new ChannelDetails(PLUGIN, preferences, database, channel -> {
        asked.add(channel);
        if (offline) {
            throw new IOException("offline");
        }
        if (blocked) {
            throw new AntiBotException(0, "too many requests");
        }
        if (channel.endsWith("closed")) {
            throw new TtrssException("closed");
        }
        return new ChannelDetails.Details("https://img/" + channel, subscribers);
    }, () -> now);

    private void subscribe(final int service, final String... channels) {
        for (final String channel : channels) {
            database.run("insert into subscriptions (service_id, url, name, notification_mode) values (" + service
                    + ", 'https://www.youtube.com/channel/" + channel + "#ttrss', '" + channel + "', 0)");
        }
    }

    private String withPicture() {
        return database.text("select count(*) from subscriptions where avatar_url is not null");
    }

    @Test
    void unsubscribedChannelsAreForgotten() throws Exception {
        subscribe(PLUGIN, "UCa", "UCb");
        details.run();
        database.run("delete from subscriptions where name = 'UCb'");
        details.run();
        assertEquals("https://img/channel/UCa", ChannelDetails.of(preferences, "channel/UCa").picture);
        assertFalse(preferences.getString(ChannelDetails.KNOWN).contains("UCb"));
    }

    @Test
    void picturesAreFilledInOnce() throws Exception {
        subscribe(PLUGIN, "UCa", "UCclosed");
        subscribe(1, "UCother");
        details.run();
        details.run();
        assertEquals(List.of("channel/UCa", "channel/UCclosed"), asked);
        assertEquals("https://img/channel/UCa", database.text("select avatar_url from subscriptions where name = 'UCa'"));
        assertEquals("1", withPicture());
        assertEquals("https://img/channel/UCa", ChannelDetails.of(preferences, "channel/UCa").picture);
        assertNull(ChannelDetails.of(preferences, "channel/UCclosed").picture);
    }

    @Test
    void aKnownPictureIsNotAskedAgain() throws Exception {
        subscribe(PLUGIN, "UCa");
        details.run();
        database.run("update subscriptions set avatar_url = null");
        details.run();
        assertEquals(1, asked.size());
        assertEquals("1", withPicture());
    }

    @Test
    void manyComeInRounds() throws Exception {
        for (int i = 0; i < 25; i++) {
            subscribe(PLUGIN, "UC" + i);
        }
        assertTrue(details.run());
        assertEquals("10", withPicture());
        assertTrue(details.run());
        assertFalse(details.run());
        assertEquals("25", withPicture());
    }

    @Test
    void theNextRoundComesWhenNothingChanged() throws Exception {
        for (int i = 0; i < 10; i++) {
            subscribe(PLUGIN, "UC" + i + "closed");
        }
        subscribe(PLUGIN, "UCa");
        assertTrue(details.run());
        assertEquals("0", withPicture());
        assertFalse(details.run());
        assertEquals("1", withPicture());
    }

    @Test
    void channelsAreAskedAgainAfterYouTubeWantedAPause() throws Exception {
        subscribe(PLUGIN, "UCa", "UCb");
        blocked = true;
        assertThrows(IOException.class, details::run);
        assertEquals(1, asked.size());
        blocked = false;
        assertFalse(details.run());
        assertEquals("2", withPicture());
    }

    @Test
    void offlineIsTriedAgain() throws Exception {
        subscribe(PLUGIN, "UCa", "UCb");
        offline = true;
        assertThrows(IOException.class, details::run);
        assertEquals(1, asked.size());
        offline = false;
        details.run();
        assertEquals("2", withPicture());
    }

    private String count() {
        return database.text("select subscriber_count from subscriptions where name = 'UCa'");
    }

    @Test
    void subscribersAreAskedAgainAfterAWeek() throws Exception {
        subscribe(PLUGIN, "UCa");
        details.run();
        assertEquals("1200", count());
        assertEquals(1200, ChannelDetails.of(preferences, "channel/UCa").subscribers);
        subscribers = 1300;
        now += 6 * 24 * 3600;
        details.run();
        assertEquals("1200", count());
        now += 2 * 24 * 3600;
        details.run();
        assertEquals("1300", count());
        assertEquals(2, asked.size());
    }

    @Test
    void aHiddenCountIsNotWrittenOverAndOver() throws Exception {
        subscribers = -1;
        subscribe(PLUGIN, "UCa");
        details.run();
        final int writes = database.writes;
        details.run();
        assertEquals(writes, database.writes);
        assertEquals("-1", count());
    }

    @Test
    void anOldCountStaysWhenYouTubeFails() throws Exception {
        subscribe(PLUGIN, "UCa");
        details.run();
        now += 8 * 24 * 3600;
        offline = true;
        assertThrows(IOException.class, details::run);
        assertEquals("1200", count());
    }
}
