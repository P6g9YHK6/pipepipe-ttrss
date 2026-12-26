package io.github.p6g9yhk6.ttrss;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

class PicturesTest {
    private static final int PLUGIN = 4711;
    private final TestDatabase database = new TestDatabase();
    private final FakePreferences preferences = new FakePreferences();
    private final List<String> asked = new ArrayList<>();
    private boolean offline;
    private final Pictures pictures = new Pictures(PLUGIN, preferences, database, channel -> {
        asked.add(channel);
        if (offline) {
            throw new IOException("offline");
        }
        if (channel.endsWith("closed")) {
            throw new TtrssException("closed");
        }
        return "https://img/" + channel;
    });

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
    void picturesAreFilledInOnce() throws Exception {
        subscribe(PLUGIN, "UCa", "UCclosed");
        subscribe(1, "UCother");
        pictures.run();
        pictures.run();
        assertEquals(List.of("channel/UCa", "channel/UCclosed"), asked);
        assertEquals("https://img/channel/UCa", database.text("select avatar_url from subscriptions where name = 'UCa'"));
        assertEquals("1", withPicture());
        assertEquals("https://img/channel/UCa", Pictures.of(preferences, "channel/UCa"));
        assertNull(Pictures.of(preferences, "channel/UCclosed"));
    }

    @Test
    void aKnownPictureIsNotAskedAgain() throws Exception {
        subscribe(PLUGIN, "UCa");
        pictures.run();
        database.run("update subscriptions set avatar_url = null");
        pictures.run();
        assertEquals(1, asked.size());
        assertEquals("1", withPicture());
    }

    @Test
    void manyComeInRounds() throws Exception {
        for (int i = 0; i < 25; i++) {
            subscribe(PLUGIN, "UC" + i);
        }
        pictures.run();
        assertEquals("10", withPicture());
        pictures.run();
        pictures.run();
        assertEquals("25", withPicture());
    }

    @Test
    void offlineIsTriedAgain() throws Exception {
        subscribe(PLUGIN, "UCa", "UCb");
        offline = true;
        assertThrows(IOException.class, pictures::run);
        assertEquals(1, asked.size());
        offline = false;
        pictures.run();
        assertEquals("2", withPicture());
    }
}
