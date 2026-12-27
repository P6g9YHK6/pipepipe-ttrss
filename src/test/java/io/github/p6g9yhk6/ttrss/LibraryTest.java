package io.github.p6g9yhk6.ttrss;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

class LibraryTest {
    private static final String FEED = "https://www.youtube.com/feeds/videos.xml?channel_id=";

    private final FakeServer server = new FakeServer();
    private final FakePreferences preferences = new FakePreferences()
            .with("url", "https://rss.example.org/").with("user", "me").with("password", "p");
    private final Library library = new Library(preferences, server,
            new ReadMarks(preferences, percent -> Collections.emptyMap()));

    private static String video(final int n) {
        return String.format("https://www.youtube.com/watch?v=video%06d", n);
    }

    private static List<Integer> ids(final List<Article> articles) {
        return articles.stream().map(a -> a.id).collect(Collectors.toList());
    }

    @Test
    void onlyYouTubeFeedsBecomeChannels() throws Exception {
        server.feed(1, "Blog", "https://example.org/feed", 3).feed(2, "Jawed", FEED + "UCa", 1);
        assertEquals(Collections.singleton("channel/UCa"), library.channels().keySet());
        assertEquals("Jawed", library.channel("channel/UCa").title);
        assertThrows(TtrssException.class, () -> library.channel("channel/UCgone"));
    }

    @Test
    void aChannelHoldsItsUnreadVideosOnly() throws Exception {
        server.feed(1, "A", FEED + "UCa", 3).feed(2, "B", FEED + "UCb", 1)
                .article(10, 1, video(1)).article(11, 1, "https://www.youtube.com/post/abc")
                .article(12, 1, video(1)).article(13, 2, video(2));
        assertEquals(List.of(10), ids(library.unread(library.channel("channel/UCa"))));
    }

    @Test
    void theSameChannelUnderTwoAddressesIsOne() throws Exception {
        server.feed(1, "A", FEED + "UCa", 1).feed(2, "A again", "http://youtube.com/feeds/videos.xml?channel_id=UCa", 1)
                .article(10, 1, video(1)).article(11, 2, video(1)).article(12, 2, video(2));
        assertEquals(1, library.channels().size());
        assertEquals(List.of(10, 12), ids(library.unread(library.channel("channel/UCa"))));
    }

    @Test
    void nothingIsAskedForAChannelWithNothingUnread() throws Exception {
        server.feed(1, "A", FEED + "UCa", 0);
        assertTrue(library.unread(library.channel("channel/UCa")).isEmpty());
        assertFalse(server.calls.contains("getHeadlines"));
    }

    @Test
    void allUnreadVideosLeaveOutOtherFeeds() throws Exception {
        server.feed(1, "Blog", "https://example.org/feed", 1).feed(2, "B", FEED + "UCb", 1)
                .article(10, 1, video(1)).article(11, 2, video(2));
        assertEquals(List.of(11), ids(library.unread()));
        assertEquals(1, Collections.frequency(server.calls, "getHeadlines"));
    }

    @Test
    void manyUnreadArticlesElsewhereLeaveNoVideoOut() throws Exception {
        server.feed(1, "Blog", "https://example.org/feed", 1000)
                .feed(2, "A", FEED + "UCa", 1).feed(3, "B", FEED + "UCb", 1);
        for (int i = 0; i < 1000; i++) {
            server.article(i, 1, "https://example.org/post/" + i);
        }
        server.article(2000, 2, video(1)).article(2001, 3, video(2));
        assertEquals(List.of(2001, 2000), ids(library.unread()));
        assertEquals(2, Collections.frequency(server.calls, "getHeadlines"));
    }

    @Test
    void longListsComeInPagesUpToTheLimit() throws Exception {
        server.feed(1, "A", FEED + "UCa", 450);
        for (int i = 0; i < 450; i++) {
            server.article(i, 1, video(i));
        }
        assertEquals(450, library.unread(library.channel("channel/UCa")).size());
        assertEquals(3, Collections.frequency(server.calls, "getHeadlines"));
        for (int i = 450; i < 700; i++) {
            server.article(i, 1, video(i));
        }
        assertEquals(Library.MAX_VIDEOS, library.unread(library.channel("channel/UCa")).size());
    }

    @Test
    void anEndedSessionIsRenewedOnce() throws Exception {
        server.feed(1, "A", FEED + "UCa", 1).article(10, 1, video(1));
        final Library.Channel channel = library.channel("channel/UCa");
        server.endSessions();
        assertEquals(1, library.unread(channel).size());
        assertEquals(2, Collections.frequency(server.calls, "login"));
    }

    @Test
    void manyChannelsShareOneSessionAndOneList() throws Exception {
        for (int i = 0; i < 20; i++) {
            server.feed(i, "C" + i, FEED + "UC" + i, 1).article(i, i, video(i));
        }
        final List<Throwable> problems = Collections.synchronizedList(new ArrayList<>());
        final List<Thread> threads = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            final String id = "channel/UC" + i;
            final Thread thread = new Thread(() -> {
                try {
                    assertEquals(1, library.unread(library.channel(id)).size());
                } catch (final Throwable t) {
                    problems.add(t);
                }
            });
            threads.add(thread);
            thread.start();
        }
        for (final Thread thread : threads) {
            thread.join();
        }
        assertEquals(List.of(), problems);
        assertEquals(1, Collections.frequency(server.calls, "login"));
        assertEquals(1, Collections.frequency(server.calls, "getFeeds"));
    }

    @Test
    void theProxyPasswordIsSentOnlyWhenSet() throws Exception {
        library.channels();
        assertEquals("https://rss.example.org/api/", server.url);
        assertFalse(server.headers.containsKey("Authorization"));
        preferences.with("proxy_user", "gate").with("proxy_password", "k\u00e9y");
        library.channels();
        assertEquals(List.of("Basic Z2F0ZTprw6l5"), server.headers.get("Authorization"));
    }

    @Test
    void problemsAreExplained() {
        server.loginError = "API_DISABLED";
        assertTrue(message().contains("API access is off"));
        server.status = 401;
        assertTrue(message().contains("like a sign-in page"));
        preferences.with("proxy_user", "gate");
        assertTrue(message().contains("check the proxy user"));
        preferences.with("proxy_user", "");
        server.status = 200;
        server.page = "<html>Sign in</html>";
        assertTrue(message().contains("not from the Tiny Tiny RSS API"));
    }

    @Test
    void aRefusedPasswordIsNotTriedForEveryChannel() throws Exception {
        server.loginError = "LOGIN_ERROR";
        for (int i = 0; i < 5; i++) {
            assertTrue(message().contains("app password"));
        }
        assertEquals(List.of("login"), server.calls);
        server.loginError = null;
        preferences.with("password", "right");
        library.channels();
    }

    private String message() {
        return assertThrows(TtrssException.class, library::channels).getMessage();
    }

    @Test
    void anUnreachableServerIsAnErrorNotAnEmptyList() throws Exception {
        server.feed(1, "A", FEED + "UCa", 1);
        final Library.Channel channel = library.channel("channel/UCa");
        server.down = true;
        assertThrows(IOException.class, () -> library.unread(channel));
    }

}
