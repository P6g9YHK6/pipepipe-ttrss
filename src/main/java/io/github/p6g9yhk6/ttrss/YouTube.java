package io.github.p6g9yhk6.ttrss;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads YouTube addresses. A channel is known by its path on youtube.com ("channel/UC...",
 * "playlist/PL...", "user/name"), which stays the same when the feed is added again in
 * Tiny Tiny RSS, unlike the number of the feed.
 */
final class YouTube {
    /** Tells the subscriptions of this plugin apart from normal YouTube ones. */
    private static final String MARK = "#ttrss";
    private static final String SITE = "https://www.youtube.com/";

    private static final Pattern FEED = Pattern.compile(
            "^https?://(?:www\\.)?youtube\\.com/feeds/videos\\.xml\\?(?:.*&)?(channel_id|playlist_id|user)=([\\w.-]+)",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern VIDEO = Pattern.compile(
            "^https?://(?:(?:www\\.|m\\.)?youtube\\.com/(?:watch\\?(?:.*&)?v=|shorts/|live/|embed/)|youtu\\.be/)"
                    + "([\\w-]{11})(?![\\w-])", Pattern.CASE_INSENSITIVE);
    private static final Pattern PAGE = Pattern.compile(
            "^https://www\\.youtube\\.com/(?:(channel|user)/|(playlist)\\?list=)([\\w.-]+)" + MARK + "$");

    private static final Pattern CHANNEL = Pattern.compile(
            "^https?://(?:www\\.|m\\.)?youtube\\.com/(channel/UC[\\w-]{22}|user/[\\w.-]+)/?$");

    private YouTube() { }

    /** @return the channel of a YouTube feed address, null for any other feed */
    static String channelOfFeed(final String feedUrl) {
        final Matcher m = FEED.matcher(feedUrl);
        if (!m.find()) {
            return null;
        }
        switch (m.group(1).toLowerCase(java.util.Locale.ROOT)) {
            case "channel_id":
                return "channel/" + m.group(2);
            case "playlist_id":
                return "playlist/" + m.group(2);
            default:
                return "user/" + m.group(2);
        }
    }

    /** @return the address of the feed YouTube has for a channel */
    static String feed(final String channel) {
        final int slash = channel.indexOf('/');
        final String kind = channel.substring(0, slash);
        return SITE + "feeds/videos.xml?" + ("user".equals(kind) ? kind : kind + "_id") + "="
                + channel.substring(slash + 1);
    }

    /** @return the channel of a subscription to PipePipe's own YouTube service, null when it has no feed */
    static String channelOfPage(final String url) {
        final Matcher m = CHANNEL.matcher(url);
        return m.find() ? m.group(1) : null;
    }

    /** @return the page of a channel on youtube.com */
    static String page(final String channel) {
        return SITE + (channel.startsWith("playlist/")
                ? "playlist?list=" + channel.substring("playlist/".length()) : channel);
    }

    /** @return the address PipePipe stores for the subscription: the YouTube page, marked */
    static String subscription(final String channel) {
        return page(channel) + MARK;
    }

    /** @return the channel of a subscription address, null when it is not one of this plugin */
    static String channelOfSubscription(final String url) {
        final Matcher m = PAGE.matcher(url);
        return m.find() ? (m.group(1) != null ? m.group(1) : m.group(2)) + "/" + m.group(3) : null;
    }

    /** @return the id of the video an article links to, null when it is not a YouTube video */
    static String videoId(final String link) {
        final Matcher m = VIDEO.matcher(link);
        return m.find() ? m.group(1) : null;
    }

    /** @return the address PipePipe's own YouTube service gives a video */
    static String video(final String id) {
        return SITE + "watch?v=" + id;
    }

    static String thumbnail(final String id) {
        return "https://i.ytimg.com/vi/" + id + "/hqdefault.jpg";
    }

    static boolean isShort(final String link) {
        return link.contains("/shorts/");
    }
}
