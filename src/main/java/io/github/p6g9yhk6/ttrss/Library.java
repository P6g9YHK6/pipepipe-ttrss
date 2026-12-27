package io.github.p6g9yhk6.ttrss;

import org.schabi.newpipe.extractor.exceptions.ExtractionException;
import org.schabi.newpipe.extractor.plugin.PluginPreferences;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The YouTube channels of Tiny Tiny RSS and their unread videos. Listing videos marks the watched ones as read. */
final class Library {
    /** What's New shows 500 videos at most. */
    static final int MAX_VIDEOS = 500;
    /** Already read videos on the page of a channel, before the older ones of YouTube. */
    private static final int MAX_READ = 30;
    /** A refresh asks for every channel in a row: one list of feeds serves them all. */
    private static final long FEEDS_KEPT_MS = 30_000;
    private static final int ALL_ARTICLES = -4;
    /** Title of the category for new channels, empty for none. */
    static final String CATEGORY = "category";

    private final PluginPreferences preferences;
    private final Http http;
    private final ReadMarks marks;
    private final Newcomers newcomers;
    private TtrssClient client;
    private Map<String, Channel> channels;
    private long channelsRead;
    /** Unread articles of every feed, YouTube or not, as of the last list of feeds. */
    private int allUnread;
    private volatile boolean settingsChanged;

    Library(final PluginPreferences preferences, final Http http, final ReadMarks marks) {
        this.preferences = preferences;
        this.http = http;
        this.marks = marks;
        this.newcomers = new Newcomers(preferences);
        preferences.addChangeListener(key -> {
            if (isSetting(key)) {
                // on the main thread, which must not wait for a request to end
                settingsChanged = true;
            }
        });
    }

    /** A channel can be in Tiny Tiny RSS more than once, for example under two addresses. */
    static final class Channel {
        final String id;
        final String title;
        final List<Feed> feeds = new ArrayList<>();

        Channel(final String id, final String title) {
            this.id = id;
            this.title = title;
        }
    }

    /** @return false for what the plugin itself stores next to the settings */
    static boolean isSetting(final String key) {
        return !ReadMarks.SENT.equals(key) && !Sync.SYNCED.equals(key) && !Newcomers.ADDED.equals(key)
                && !ChannelDetails.KNOWN.equals(key)
                && !TtrssPlugin.TEST.equals(key) && !TtrssPlugin.CHOOSE_CATEGORY.equals(key);
    }

    /** @return whether the settings are filled in, there is nothing to report before that */
    boolean configured() {
        for (final String key : new String[]{"url", "user", "password"}) {
            final String value = preferences.getString(key);
            if (value == null || value.trim().isEmpty()) {
                return false;
            }
        }
        return true;
    }

    List<Category> categories() throws IOException, ExtractionException {
        return client().categories();
    }

    /** @return the id of the category chosen for new channels, 0 for none */
    int categoryForNew() throws IOException, ExtractionException {
        final String title = preferences.getString(CATEGORY);
        if (title == null || title.trim().isEmpty()) {
            return 0;
        }
        for (final Category category : categories()) {
            if (category.title.equalsIgnoreCase(title.trim())) {
                return category.id;
            }
        }
        throw new TtrssException("There is no category \"" + title.trim() + "\" in Tiny Tiny RSS for new channels");
    }

    /** The channels as they are on the server right now. */
    synchronized Map<String, Channel> currentChannels() throws IOException, ExtractionException {
        channels = null;
        return channels();
    }

    /** Subscribes to a channel in Tiny Tiny RSS. Its videos up to now count as read. */
    void add(final String channel, final int categoryId) throws IOException, ExtractionException {
        // first, in case the answer gets lost
        newcomers.add(channel);
        try {
            if (!client().subscribe(YouTube.feed(channel), categoryId)) {
                newcomers.remove(channel);
            }
        } catch (final TtrssException e) {
            newcomers.remove(channel);
            throw e;
        }
    }

    void remove(final Channel channel) throws IOException, ExtractionException {
        for (final Feed feed : channel.feeds) {
            client().unsubscribe(feed.id);
        }
        newcomers.remove(channel.id);
    }

    /** Has the server load the videos of channels that were just added. */
    void load(final Collection<String> added) throws IOException, ExtractionException {
        final Map<String, Channel> all = channels();
        for (final String id : added) {
            if (all.containsKey(id)) {
                for (final Feed feed : all.get(id).feeds) {
                    client().update(feed.id);
                }
            }
        }
        if (!added.isEmpty()) {
            currentChannels();
        }
    }

    /** Marks the past videos of added channels as read, as far as the server has them by now. */
    void settleNewcomers() throws IOException, ExtractionException {
        for (final String id : newcomers.channels()) {
            final Channel channel = channels().get(id);
            if (channel != null) {
                unread(channel);
            }
        }
    }

    /** The server loads all past videos of a feed at once, so this is over when the first are there. */
    private List<Article> withoutPast(final Channel channel, final List<Article> articles)
            throws IOException, ExtractionException {
        final long added = newcomers.added(channel.id);
        if (added == 0) {
            return articles;
        }
        final List<Article> left = new ArrayList<>();
        final List<Integer> past = new ArrayList<>();
        for (final Article article : articles) {
            if (article.updated < added) {
                past.add(article.id);
            } else {
                left.add(article);
            }
        }
        if (!past.isEmpty()) {
            client().markRead(past);
            newcomers.remove(channel.id);
        }
        return left;
    }

    synchronized Map<String, Channel> channels() throws IOException, ExtractionException {
        applySettings();
        final long now = System.nanoTime() / 1_000_000;
        if (channels == null || now - channelsRead > FEEDS_KEPT_MS) {
            final Map<String, Channel> read = new LinkedHashMap<>();
            int unread = 0;
            for (final Feed feed : client().feeds()) {
                unread += feed.unread;
                final String id = YouTube.channelOfFeed(feed.feedUrl);
                if (id != null) {
                    Channel channel = read.get(id);
                    if (channel == null) {
                        channel = new Channel(id, feed.title);
                        read.put(id, channel);
                    }
                    channel.feeds.add(feed);
                }
            }
            channels = read;
            allUnread = unread;
            channelsRead = now;
        }
        return channels;
    }

    Channel channel(final String id) throws IOException, ExtractionException {
        final Channel channel = channels().get(id);
        if (channel == null) {
            throw new TtrssException("This channel is no longer in Tiny Tiny RSS");
        }
        return channel;
    }

    List<Article> unread(final Channel channel) throws IOException, ExtractionException {
        final List<Article> articles = new ArrayList<>();
        for (final Feed feed : channel.feeds) {
            if (feed.unread > 0) {
                articles.addAll(client().unread(feed.id, MAX_VIDEOS));
            }
        }
        return videos(marks.markWatched(client(), withoutPast(channel, articles)));
    }

    /** The newest videos of a channel that are read already. */
    List<Article> read(final Channel channel, final List<Article> unread) throws IOException, ExtractionException {
        final Set<String> listed = new HashSet<>();
        for (final Article article : unread) {
            listed.add(YouTube.videoId(article.link));
        }
        final List<Article> read = new ArrayList<>();
        for (final Feed feed : channel.feeds) {
            for (final Article article : client().newest(feed.id, MAX_READ)) {
                if (!listed.contains(YouTube.videoId(article.link))) {
                    read.add(article);
                }
            }
        }
        return videos(read);
    }

    ChannelDetails.Details details(final Channel channel) {
        return ChannelDetails.of(preferences, channel.id);
    }

    /** Unread videos of all channels together, newest first. */
    List<Article> unread() throws IOException, ExtractionException {
        settleNewcomers();
        final Set<Integer> feeds = new HashSet<>();
        final List<Integer> withUnread = new ArrayList<>();
        for (final Channel channel : channels().values()) {
            for (final Feed feed : channel.feeds) {
                feeds.add(feed.id);
                if (feed.unread > 0) {
                    withUnread.add(feed.id);
                }
            }
        }
        // the unread articles of all feeds, other ones too, or those of each channel: whichever asks less
        final List<Article> articles = new ArrayList<>();
        if ((allUnread + TtrssClient.PAGE - 1) / TtrssClient.PAGE <= withUnread.size()) {
            for (final Article article : client().unread(ALL_ARTICLES, allUnread)) {
                if (feeds.contains(article.feedId)) {
                    articles.add(article);
                }
            }
        } else {
            for (final int feed : withUnread) {
                articles.addAll(client().unread(feed, MAX_VIDEOS));
            }
        }
        articles.sort(Comparator.comparingLong((Article a) -> a.updated).reversed());
        final List<Article> videos = videos(marks.markWatched(client(), articles));
        return videos.size() > MAX_VIDEOS ? videos.subList(0, MAX_VIDEOS) : videos;
    }

    /** Keeps the first article of each video, drops what is not a video. */
    private static List<Article> videos(final List<Article> articles) {
        final Map<String, Article> videos = new LinkedHashMap<>();
        for (final Article article : articles) {
            final String id = YouTube.videoId(article.link);
            if (id != null && !videos.containsKey(id)) {
                videos.put(id, article);
            }
        }
        return new ArrayList<>(videos.values());
    }

    private synchronized TtrssClient client() throws TtrssException {
        applySettings();
        if (client == null) {
            client = new TtrssClient(Settings.read(preferences), http);
        }
        return client;
    }

    private void applySettings() {
        if (settingsChanged) {
            settingsChanged = false;
            client = null;
            channels = null;
        }
    }
}
