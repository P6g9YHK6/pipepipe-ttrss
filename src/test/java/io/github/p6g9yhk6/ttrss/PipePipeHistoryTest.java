package io.github.p6g9yhk6.ttrss;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Set;

class PipePipeHistoryTest {
    private static final int PLUGIN = 4711;
    private final TestDatabase database = new TestDatabase();

    private void video(final int uid, final int service, final int seconds, final int position, final int views) {
        database.run("insert into streams values (" + uid + ", " + service
                + ", 'https://www.youtube.com/watch?v=video00000" + uid + "', " + seconds + ")",
                "insert into stream_state values (" + uid + ", " + position + ")",
                "insert into stream_history values (" + uid + ", 5" + uid + ", " + views + ")");
    }

    private Map<String, History.Watched> watched() throws Exception {
        return new PipePipeHistory(database, PLUGIN).watched(80);
    }

    @Test
    void theSharePlayedDecides() throws Exception {
        video(1, 0, 100, 80_000, 1);
        video(2, 0, 100, 79_999, 1);
        video(3, 0, 100, 101_000, 1);
        assertEquals(Set.of("video000001", "video000003"), watched().keySet());
        assertEquals("51:80000", watched().get("video000001").viewing);
    }

    @Test
    void otherServicesDoNotCount() throws Exception {
        video(1, 1, 100, 100_000, 1);
        assertTrue(watched().isEmpty());
    }

    @Test
    void liveVideosCountWhenMarkedByHand() throws Exception {
        video(1, 0, 0, 9_000_000, 1);
        video(2, 0, 0, 0, 0);
        assertEquals(Set.of("video000002"), watched().keySet());
    }

    @Test
    void theChannelComesFromWhatsNew() throws Exception {
        video(1, 0, 100, 90_000, 1);
        assertNull(watched().get("video000001").channel);
        database.run("insert into subscriptions values (7, 0, 'https://www.youtube.com/channel/UCa', 'A', null, 0, null, 0)",
                "insert into subscriptions values (8, " + PLUGIN
                        + ", 'https://www.youtube.com/channel/UCa#ttrss', 'A', null, 0, null, 0)",
                "insert into feed values (1, 7)", "insert into feed values (1, 8)");
        assertEquals("channel/UCa", watched().get("video000001").channel);
    }

    @Test
    void nothingIsReadBeforePipePipeHasADatabase() throws Exception {
        video(1, 0, 100, 90_000, 1);
        database.ready = false;
        assertTrue(watched().isEmpty());
    }
}
