package io.github.p6g9yhk6.ttrss;

import com.grack.nanojson.JsonArray;
import com.grack.nanojson.JsonObject;
import com.grack.nanojson.JsonParser;
import com.grack.nanojson.JsonParserException;
import com.grack.nanojson.JsonWriter;

import org.schabi.newpipe.extractor.downloader.Response;
import org.schabi.newpipe.extractor.exceptions.ExtractionException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/** Talks to the JSON API of Tiny Tiny RSS (https://tt-rss.org/docs/API-Reference.html). */
final class TtrssClient {
    /** Every feed the user subscribed to, without labels and other virtual feeds. */
    private static final int ALL_REAL_FEEDS = -3;
    private static final String LOGIN_ERROR = "LOGIN_ERROR";
    private static final int SET_TO_FALSE = 0;
    private static final int UNREAD = 2;
    /** The most articles the API gives at once. */
    static final int PAGE = 200;
    /**
     * After a refused password, Tiny Tiny RSS refuses the right one too for 5 seconds, and starts
     * over with every try. PipePipe loads many channels at once, so none may ask in the meantime.
     */
    private static final long PAUSE_AFTER_REFUSAL = TimeUnit.SECONDS.toNanos(10);

    private final Settings settings;
    private final Http http;
    private String session;
    private boolean refused;
    private long refusedAt;

    TtrssClient(final Settings settings, final Http http) {
        this.settings = settings;
        this.http = http;
    }

    void logIn() throws IOException, ExtractionException {
        signIn(null);
    }

    /** @return whether the API gave this answer, and not a sign-in page or another website */
    static boolean isApiAnswer(final Response response) {
        try {
            final JsonObject answer = JsonParser.object().from(response.responseBody());
            return answer.has("status") && answer.has("content");
        } catch (final JsonParserException e) {
            return false;
        }
    }

    List<Feed> feeds() throws IOException, ExtractionException {
        final JsonObject request = new JsonObject();
        request.put("cat_id", ALL_REAL_FEEDS);
        final List<Feed> feeds = new ArrayList<>();
        for (final Object o : array(call("getFeeds", request))) {
            final JsonObject feed = (JsonObject) o;
            feeds.add(new Feed(feed.getInt("id"), feed.getString("title", ""),
                    feed.getString("feed_url", ""), feed.getInt("unread", 0), feed.getInt("cat_id", 0)));
        }
        return feeds;
    }

    /** The categories made by the user, in their order. */
    List<Category> categories() throws IOException, ExtractionException {
        final JsonObject request = new JsonObject();
        // new channels may go to one without feeds
        request.put("include_empty", true);
        final List<Category> categories = new ArrayList<>();
        for (final Object o : array(call("getCategories", request))) {
            final JsonObject category = (JsonObject) o;
            final int id = number(category.get("id"));
            // the others are "Uncategorized", "Special" and "Labels"
            if (id > 0) {
                categories.add(new Category(id, category.getString("title", ""), category.getInt("order_id", 0)));
            }
        }
        categories.sort(Comparator.comparingInt((Category c) -> c.order).thenComparing(c -> c.title));
        return categories;
    }

    /** Unread articles of a feed, newest first, at most {@code max}. */
    List<Article> unread(final int feedId, final int max) throws IOException, ExtractionException {
        return articles(feedId, "unread", max);
    }

    /** The newest articles of a feed, read or not, at most {@code max}. */
    List<Article> newest(final int feedId, final int max) throws IOException, ExtractionException {
        return articles(feedId, "all_articles", max);
    }

    private List<Article> articles(final int feedId, final String which, final int max)
            throws IOException, ExtractionException {
        final List<Article> articles = new ArrayList<>();
        while (articles.size() < max) {
            final JsonObject request = new JsonObject();
            request.put("feed_id", feedId);
            request.put("view_mode", which);
            request.put("order_by", "feed_dates");
            request.put("limit", Math.min(PAGE, max));
            request.put("skip", articles.size());
            final JsonArray page = array(call("getHeadlines", request));
            for (final Object o : page) {
                final JsonObject article = (JsonObject) o;
                articles.add(new Article(article.getInt("id"), number(article.get("feed_id")),
                        article.getString("title", ""), article.getString("link", ""),
                        article.getString("author", ""), article.getString("feed_title", ""),
                        article.getLong("updated", 0)));
            }
            if (page.size() < Math.min(PAGE, max)) {
                break;
            }
        }
        return articles.size() > max ? articles.subList(0, max) : articles;
    }

    /** @return whether the feed is new; false when it was there already */
    boolean subscribe(final String feedUrl, final int categoryId) throws IOException, ExtractionException {
        final JsonObject request = new JsonObject();
        request.put("feed_url", feedUrl);
        request.put("category_id", categoryId);
        final Object content = call("subscribeToFeed", request);
        final JsonObject status = content instanceof JsonObject
                ? ((JsonObject) content).getObject("status", new JsonObject()) : new JsonObject();
        final int code = status.getInt("code", -1);
        if (code != 0 && code != 1) {
            throw new TtrssException(status.getString("message", "error " + code));
        }
        return code == 1;
    }

    void unsubscribe(final int feedId) throws IOException, ExtractionException {
        final JsonObject request = new JsonObject();
        request.put("feed_id", feedId);
        call("unsubscribeFeed", request);
    }

    /** Has the server load a feed now instead of at its next round. */
    void update(final int feedId) throws IOException, ExtractionException {
        final JsonObject request = new JsonObject();
        request.put("feed_id", feedId);
        request.put("force_update", true);
        request.put("limit", 1);
        call("getHeadlines", request);
    }

    void markRead(final Collection<Integer> articleIds) throws IOException, ExtractionException {
        final StringBuilder ids = new StringBuilder();
        for (final int id : articleIds) {
            ids.append(ids.length() == 0 ? "" : ",").append(id);
        }
        final JsonObject request = new JsonObject();
        request.put("article_ids", ids.toString());
        request.put("mode", SET_TO_FALSE);
        request.put("field", UNREAD);
        call("updateArticle", request);
    }

    /** Runs one API call, signing in first when there is no session or it ended. */
    private Object call(final String op, final JsonObject request) throws IOException, ExtractionException {
        final String used = signIn(null);
        request.put("sid", used);
        JsonObject answer = send(op, request);
        if ("NOT_LOGGED_IN".equals(error(answer))) {
            request.put("sid", signIn(used));
            answer = send(op, request);
        }
        final String error = error(answer);
        if (error != null) {
            throw new TtrssException(explain(error));
        }
        return answer.get("content");
    }

    /** One session for all threads: PipePipe loads several channels at the same time. */
    private synchronized String signIn(final String ended) throws IOException, ExtractionException {
        if (session == null || session.equals(ended)) {
            session = null;
            if (refused && System.nanoTime() - refusedAt < PAUSE_AFTER_REFUSAL) {
                throw new TtrssException(explain(LOGIN_ERROR));
            }
            final JsonObject request = new JsonObject();
            request.put("user", settings.user);
            request.put("password", settings.password);
            final JsonObject answer = send("login", request);
            final String error = error(answer);
            refused = LOGIN_ERROR.equals(error);
            refusedAt = System.nanoTime();
            if (error != null) {
                throw new TtrssException(explain(error));
            }
            session = answer.getObject("content").getString("session_id");
        }
        return session;
    }

    private JsonObject send(final String op, final JsonObject request) throws IOException, ExtractionException {
        request.put("op", op);
        final Map<String, List<String>> headers = new HashMap<>();
        headers.put("Content-Type", Collections.singletonList("application/json"));
        if (!settings.proxyUser.isEmpty()) {
            headers.put("Authorization", Collections.singletonList("Basic " + Base64.encode(
                    (settings.proxyUser + ":" + settings.proxyPassword).getBytes(StandardCharsets.UTF_8))));
        }
        final Response response = http.post(settings.url + "/api/", headers,
                JsonWriter.string(request).getBytes(StandardCharsets.UTF_8));
        switch (response.responseCode()) {
            case 200:
                break;
            case 401:
            case 403:
                throw new TtrssException(settings.proxyUser.isEmpty()
                        ? "Something in front of Tiny Tiny RSS refused access, like a sign-in page or a firewall."
                                + " If it asks for a user and password, fill in the proxy ones in the plugin settings"
                        : "The proxy in front of Tiny Tiny RSS refused access: "
                                + "check the proxy user and password in the plugin settings");
            case 404:
                throw new TtrssException("No Tiny Tiny RSS at " + settings.url);
            default:
                throw new TtrssException("Tiny Tiny RSS answered with error " + response.responseCode());
        }
        try {
            final JsonObject answer = JsonParser.object().from(response.responseBody());
            if (answer.has("status") && answer.has("content")) {
                return answer;
            }
        } catch (final JsonParserException e) {
            throw new TtrssException("The answer is not from the Tiny Tiny RSS API: "
                    + "check the address, and that no sign-in page is in front of it", e);
        }
        throw new TtrssException("The answer is not from the Tiny Tiny RSS API: check the address");
    }

    private static String error(final JsonObject answer) {
        if (answer.getInt("status", 0) == 0) {
            return null;
        }
        final Object content = answer.get("content");
        return content instanceof JsonObject ? ((JsonObject) content).getString("error", "unknown") : "unknown";
    }

    private static String explain(final String error) {
        switch (error) {
            case LOGIN_ERROR:
                return "Tiny Tiny RSS refused the user or app password in the plugin settings. "
                        + "If they were just corrected, try again in 10 seconds";
            case "API_DISABLED":
                return "API access is off: turn it on in the Tiny Tiny RSS preferences";
            default:
                return "Tiny Tiny RSS answered with the error " + error;
        }
    }

    private static JsonArray array(final Object content) throws TtrssException {
        if (content instanceof JsonArray) {
            return (JsonArray) content;
        }
        throw new TtrssException("Unexpected answer from Tiny Tiny RSS");
    }

    /** Some versions send feed ids as text. */
    private static int number(final Object value) {
        try {
            return value == null ? 0 : (int) Double.parseDouble(value.toString());
        } catch (final NumberFormatException e) {
            return 0;
        }
    }
}
