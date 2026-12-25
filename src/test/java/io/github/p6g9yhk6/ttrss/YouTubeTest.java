package io.github.p6g9yhk6.ttrss;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class YouTubeTest {
    @ParameterizedTest
    @CsvSource({
        "https://www.youtube.com/feeds/videos.xml?channel_id=UC4QobU6STFB0P71PMvOGN5A, channel/UC4QobU6STFB0P71PMvOGN5A",
        "http://youtube.com/feeds/videos.xml?playlist_id=UULF4QobU6STFB0P71PMvOGN5A, playlist/UULF4QobU6STFB0P71PMvOGN5A",
        "https://www.youtube.com/feeds/videos.xml?hl=en&user=jawed, user/jawed",
    })
    void channelSurvivesTheTripThroughASubscription(final String feed, final String channel) {
        assertEquals(channel, YouTube.channelOfFeed(feed));
        assertEquals(channel, YouTube.channelOfSubscription(YouTube.subscription(channel)));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "https://example.org/feed.xml",
        "https://example.org/?u=https://www.youtube.com/feeds/videos.xml?channel_id=UC1",
        "https://rsshub.example.org/youtube/channel/UC4QobU6STFB0P71PMvOGN5A",
        "",
    })
    void otherFeedsAreNotChannels(final String feed) {
        assertNull(YouTube.channelOfFeed(feed));
    }

    @Test
    void normalYouTubePagesAreLeftToYouTube() {
        assertNull(YouTube.channelOfSubscription("https://www.youtube.com/channel/UC4QobU6STFB0P71PMvOGN5A"));
        assertNull(YouTube.channelOfSubscription("https://example.org/channel/UC1#ttrss"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "https://www.youtube.com/watch?v=jNQXAC9IVRw",
        "https://www.youtube.com/watch?feature=x&v=jNQXAC9IVRw&t=3",
        "https://m.youtube.com/shorts/jNQXAC9IVRw",
        "https://www.youtube.com/live/jNQXAC9IVRw?si=a",
        "https://youtu.be/jNQXAC9IVRw",
    })
    void videoLinks(final String link) {
        assertEquals("jNQXAC9IVRw", YouTube.videoId(link));
    }

    @ParameterizedTest
    @ValueSource(strings = {"https://www.youtube.com/@jawed", "https://example.org/watch?v=jNQXAC9IVRw", ""})
    void otherLinksAreNotVideos(final String link) {
        assertNull(YouTube.videoId(link));
    }

    @Test
    void feedAddressesCanBeReadBack() {
        for (final String channel : new String[]{"channel/UC4QobU6STFB0P71PMvOGN5A", "playlist/PL1", "user/some.one"}) {
            assertEquals(channel, YouTube.channelOfFeed(YouTube.feed(channel)));
        }
    }

    @Test
    void channelsOfPipePipeAreKnown() {
        assertEquals("channel/UC4QobU6STFB0P71PMvOGN5A",
                YouTube.channelOfPage("https://www.youtube.com/channel/UC4QobU6STFB0P71PMvOGN5A"));
        assertNull(YouTube.channelOfPage("https://www.youtube.com/@name"));
        assertNull(YouTube.channelOfPage("https://www.youtube.com/channel/UC4QobU6STFB0P71PMvOGN5A#ttrss"));
    }
}
