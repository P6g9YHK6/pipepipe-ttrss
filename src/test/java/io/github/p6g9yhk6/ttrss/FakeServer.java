package io.github.p6g9yhk6.ttrss;

import com.grack.nanojson.JsonArray;
import com.grack.nanojson.JsonObject;
import com.grack.nanojson.JsonParser;
import com.grack.nanojson.JsonParserException;
import com.grack.nanojson.JsonWriter;

import org.schabi.newpipe.extractor.downloader.Response;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/** Answers like the API of Tiny Tiny RSS (classes/API.php, API level 25). */
final class FakeServer implements Http {
    final JsonArray feeds = new JsonArray();
    final JsonArray articles = new JsonArray();
    final JsonArray categories = new JsonArray();
    final List<Integer> read = new ArrayList<>();
    final List<String> calls = new ArrayList<>();
    Map<String, List<String>> headers;
    String url;
    String loginError;
    /** Set to answer with this instead, as a proxy or a wrong address would. */
    int status = 200;
    String page;
    boolean down;
    boolean refuseFeeds;
    /** Set to have new feeds stay empty until load() is called. */
    boolean slow;
    private int sessions;

    FakeServer feed(final int id, final String title, final String feedUrl, final int unread) {
        final JsonObject o = new JsonObject();
        o.put("id", id);
        o.put("title", title);
        o.put("feed_url", feedUrl);
        o.put("unread", unread);
        feeds.add(o);
        return this;
    }

    FakeServer category(final int id, final String title, final int order, final int... feedIds) {
        final JsonObject o = new JsonObject();
        o.put("id", id);
        o.put("title", title);
        o.put("order_id", order);
        categories.add(o);
        for (final Object feed : feeds) {
            for (final int feedId : feedIds) {
                if (((JsonObject) feed).getInt("id") == feedId) {
                    ((JsonObject) feed).put("cat_id", id);
                }
            }
        }
        return this;
    }

    FakeServer article(final int id, final int feed, final String link) {
        final JsonObject o = new JsonObject();
        o.put("id", id);
        // text, as the API does for articles
        o.put("feed_id", "" + feed);
        o.put("title", "Article " + id);
        o.put("link", link);
        o.put("author", "Author " + feed);
        o.put("feed_title", "Feed " + feed);
        o.put("updated", 1_700_000_000L + id);
        articles.add(o);
        return this;
    }

    /** Gives a feed one video from the past and one from the future. */
    void load(final int feedId) {
        final int id = 10 * feedId;
        article(id, feedId, "https://www.youtube.com/watch?v=pastvideo" + (10 + feedId % 90));
        article(id + 1, feedId, "https://www.youtube.com/watch?v=nextvideo" + (10 + feedId % 90));
        ((JsonObject) articles.get(articles.size() - 1)).put("updated", System.currentTimeMillis() / 1000 + 1000);
        for (final Object feed : feeds) {
            if (((JsonObject) feed).getInt("id") == feedId) {
                ((JsonObject) feed).put("unread", 2);
            }
        }
    }

    void endSessions() {
        sessions++;
    }

    @Override
    public synchronized Response post(final String to, final Map<String, List<String>> sent, final byte[] body)
            throws IOException {
        if (down) {
            throw new IOException("unreachable");
        }
        url = to;
        headers = sent;
        if (status != 200 || page != null) {
            return respond(status, page == null ? "" : page);
        }
        final JsonObject request;
        try {
            request = JsonParser.object().from(new String(body, StandardCharsets.UTF_8));
        } catch (final JsonParserException e) {
            throw new IOException(e);
        }
        final String op = request.getString("op");
        calls.add(op);
        if ("login".equals(op)) {
            if (loginError != null) {
                return error(loginError);
            }
            sessions++;
            final JsonObject content = new JsonObject();
            content.put("session_id", "s" + sessions);
            return ok(content);
        }
        if (!("s" + sessions).equals(request.getString("sid"))) {
            return error("NOT_LOGGED_IN");
        }
        if ("getFeeds".equals(op)) {
            return ok(feeds);
        }
        if ("getCategories".equals(op)) {
            final JsonArray listed = new JsonArray();
            for (final Object category : categories) {
                final int id = ((JsonObject) category).getInt("id");
                if (request.getBoolean("include_empty", false)
                        || feeds.stream().anyMatch(f -> ((JsonObject) f).getInt("cat_id") == id)) {
                    listed.add(category);
                }
            }
            return ok(listed);
        }
        if ("subscribeToFeed".equals(op)) {
            final String feedUrl = request.getString("feed_url");
            final JsonObject state = new JsonObject();
            state.put("code", refuseFeeds ? 5 : 1);
            state.put("message", "404 Not Found");
            if (!refuseFeeds) {
                feed(100 + feeds.size(), "New " + feeds.size(), feedUrl, 0);
                ((JsonObject) feeds.get(feeds.size() - 1)).put("cat_id", request.getInt("category_id"));
            }
            final JsonObject content = new JsonObject();
            content.put("status", state);
            return ok(content);
        }
        if ("unsubscribeFeed".equals(op)) {
            feeds.removeIf(f -> ((JsonObject) f).getInt("id") == request.getInt("feed_id"));
            return ok(new JsonObject());
        }
        if ("getHeadlines".equals(op) && request.getBoolean("force_update", false) && !slow) {
            load(request.getInt("feed_id"));
        }
        if ("updateArticle".equals(op)) {
            // only "set unread to false" is known here
            if (request.getInt("mode", -1) != 0 || request.getInt("field", -1) != 2) {
                return error("INCORRECT_USAGE");
            }
            for (final String id : request.getString("article_ids").split(",")) {
                read.add(Integer.parseInt(id));
            }
            return ok(new JsonObject());
        }
        final int feed = request.getInt("feed_id");
        final int skip = request.getInt("skip");
        final JsonArray found = new JsonArray();
        int seen = 0;
        for (final Object o : articles) {
            if (!"all_articles".equals(request.getString("view_mode")) && read.contains(((JsonObject) o).getInt("id"))) {
                continue;
            }
            if (feed == -4 || ("" + feed).equals(((JsonObject) o).getString("feed_id"))) {
                if (seen++ >= skip && found.size() < Math.min(200, request.getInt("limit"))) {
                    found.add(o);
                }
            }
        }
        return ok(found);
    }

    private Response ok(final Object content) {
        return answer(0, content);
    }

    private Response error(final String code) {
        final JsonObject content = new JsonObject();
        content.put("error", code);
        return answer(1, content);
    }

    private Response answer(final int state, final Object content) {
        final JsonObject o = new JsonObject();
        o.put("seq", 0);
        o.put("status", state);
        o.put("content", content);
        return respond(200, JsonWriter.string(o));
    }

    private Response respond(final int code, final String body) {
        return new Response(code, "", Collections.emptyMap(), body,
                body.getBytes(StandardCharsets.UTF_8), url);
    }
}
