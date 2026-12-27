package io.github.p6g9yhk6.ttrss;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

class ReadMarksTest {
    private static final String CHANNEL = "channel/UCa";
    private static final String A = "aaaaaaaaaaa";
    private static final String B = "bbbbbbbbbbb";

    private final FakeServer server = new FakeServer()
            .feed(1, "A", "https://www.youtube.com/feeds/videos.xml?channel_id=UCa", 3)
            .article(10, 1, "https://www.youtube.com/watch?v=" + A)
            .article(11, 1, "https://www.youtube.com/watch?v=" + B)
            .article(12, 1, "https://youtu.be/" + A);
    private final FakePreferences preferences = new FakePreferences()
            .with("url", "https://rss.example.org").with("user", "me").with("password", "p");
    private final Map<String, History.Watched> history = new HashMap<>();
    private int asked;

    private Library library;
    private ReadMarks marks;

    ReadMarksTest() {
        restart();
    }

    private void restart() {
        marks = new ReadMarks(preferences, percent -> {
            asked = percent;
            return new HashMap<>(history);
        });
        library = new Library(preferences, server, marks);
    }

    private void watch(final String video, final String viewing) {
        history.put(video, new History.Watched(viewing, CHANNEL));
    }

    private List<Integer> listed() throws Exception {
        return library.unread(library.channel(CHANNEL)).stream().map(a -> a.id).collect(Collectors.toList());
    }

    @Test
    void videosGoneFromTheHistoryAreForgotten() throws Exception {
        watch(A, "1:90");
        marks.send(library);
        history.clear();
        watch(B, "2:90");
        marks.send(library);
        assertEquals("{\"" + B + "\":\"2:90\"}", preferences.getString(ReadMarks.SENT));
    }

    @Test
    void everyArticleOfAWatchedVideoIsRead() throws Exception {
        watch(A, "1:90");
        marks.send(library);
        assertEquals(List.of(10, 12), server.read);
        assertEquals(List.of(11), listed());
    }

    @Test
    void nothingIsAskedWithoutSomethingNewToMark() throws Exception {
        marks.send(library);
        history.put(A, new History.Watched("1:90", null));
        marks.send(library);
        assertEquals(List.of(), server.calls);
        watch(A, "1:90");
        marks.send(library);
        final int calls = server.calls.size();
        marks.send(library);
        restart();
        marks.send(library);
        assertEquals(calls, server.calls.size());
    }

    @Test
    void anArticleSetBackToUnreadStaysUntilWatchedAgain() throws Exception {
        watch(A, "1:90");
        marks.send(library);
        server.read.clear();
        marks.send(library);
        assertEquals(List.of(10, 11), listed());
        assertEquals(List.of(), server.read);
        watch(A, "2:90");
        marks.send(library);
        assertEquals(List.of(10, 12), server.read);
    }

    @Test
    void whatCouldNotBeSentIsSentLaterEvenAfterARestart() throws Exception {
        watch(A, "1:90");
        server.down = true;
        assertThrows(IOException.class, () -> marks.send(library));
        restart();
        server.down = false;
        marks.send(library);
        assertEquals(List.of(10, 12), server.read);
    }

    @Test
    void aChannelGoneFromTheServerIsNotAskedForAgain() throws Exception {
        history.put(A, new History.Watched("1:90", "channel/UCgone"));
        marks.send(library);
        final int calls = server.calls.size();
        restart();
        marks.send(library);
        assertEquals(calls, server.calls.size());
        assertEquals(List.of(), server.read);
    }

    @Test
    void anUnreadableHistoryStillShowsTheVideos() throws Exception {
        marks = new ReadMarks(preferences, percent -> {
            throw new TtrssException("other version");
        });
        library = new Library(preferences, server, marks);
        assertEquals(List.of(10, 11), listed());
        assertThrows(TtrssException.class, () -> marks.send(library));
    }

    @Test
    void theShareToWatchIsASetting() throws Exception {
        marks.send(library);
        assertEquals(80, asked);
        preferences.with("percent", "95");
        marks.send(library);
        assertEquals(95, asked);
    }
}
