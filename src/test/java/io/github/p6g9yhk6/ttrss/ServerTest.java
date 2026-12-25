package io.github.p6g9yhk6.ttrss;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.schabi.newpipe.extractor.downloader.Response;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Uses the real Tiny Tiny RSS named by TTRSS_URL, TTRSS_USER and TTRSS_PASSWORD. */
@Tag("server")
class ServerTest {
    private final HttpClient http = HttpClient.newHttpClient();
    private final String url = System.getenv("TTRSS_URL");

    private TtrssClient client(final String password) {
        assertNotNull(url, "TTRSS_URL is not set");
        return new TtrssClient(new Settings(url, System.getenv("TTRSS_USER"), password, "", ""), this::post);
    }

    private Response post(final String to, final Map<String, List<String>> headers, final byte[] body)
            throws IOException {
        final HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(to))
                .POST(HttpRequest.BodyPublishers.ofByteArray(body));
        headers.forEach((name, values) -> values.forEach(value -> request.header(name, value)));
        try {
            final HttpResponse<String> answer = http.send(request.build(), HttpResponse.BodyHandlers.ofString());
            return new Response(answer.statusCode(), "", answer.headers().map(), answer.body(),
                    answer.body().getBytes(java.nio.charset.StandardCharsets.UTF_8), to);
        } catch (final InterruptedException e) {
            throw new IOException(e);
        }
    }

    @Test
    void listsUnreadVideosOfAChannel() throws Exception {
        final TtrssClient client = client(System.getenv("TTRSS_PASSWORD"));
        int channels = 0;
        int videos = 0;
        for (final Feed feed : client.feeds()) {
            if (YouTube.channelOfFeed(feed.feedUrl) == null) {
                continue;
            }
            channels++;
            final List<Article> unread = client.unread(feed.id, Library.MAX_VIDEOS);
            assertEquals(Math.min(feed.unread, Library.MAX_VIDEOS), unread.size(), feed.title);
            final Set<Integer> ids = new HashSet<>();
            for (final Article article : unread) {
                assertEquals(feed.id, article.feedId);
                assertTrue(ids.add(article.id), "article twice: " + article.id);
                assertNotNull(YouTube.videoId(article.link), article.link);
                assertFalse(article.title.isEmpty());
                assertTrue(article.updated > 1_100_000_000L, "date of " + article.id);
                videos++;
            }
        }
        System.out.println(channels + " channels, " + videos + " unread videos");
        assertTrue(channels > 0, "no YouTube feed to test with");
        assertTrue(videos > 0, "no unread video to test with");
    }

    /** Changes the server, so only on request. */
    @Test
    @EnabledIfEnvironmentVariable(named = "TTRSS_MARK_READ", matches = "1")
    void marksArticlesAsRead() throws Exception {
        final TtrssClient client = client(System.getenv("TTRSS_PASSWORD"));
        for (final Feed feed : client.feeds()) {
            final List<Article> unread = client.unread(feed.id, Library.MAX_VIDEOS);
            if (YouTube.channelOfFeed(feed.feedUrl) != null && unread.size() > 1) {
                client.markRead(List.of(unread.get(0).id));
                final List<Article> left = client.unread(feed.id, Library.MAX_VIDEOS);
                assertEquals(unread.size() - 1, left.size());
                assertTrue(left.stream().noneMatch(article -> article.id == unread.get(0).id));
                return;
            }
        }
        throw new AssertionError("no channel with two unread videos to test with");
    }

    @Test
    void aWrongPasswordIsExplained() throws Exception {
        final TtrssException e = assertThrows(TtrssException.class, () -> client("wrong").feeds());
        assertTrue(e.getMessage().contains("app password"), e.getMessage());
        // the server refuses the right password too for the next 5 seconds
        Thread.sleep(6000);
    }
}
