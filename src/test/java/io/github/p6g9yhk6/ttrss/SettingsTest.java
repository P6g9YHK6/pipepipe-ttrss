package io.github.p6g9yhk6.ttrss;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class SettingsTest {
    @ParameterizedTest
    @ValueSource(strings = {
        "https://rss.example.org/tt-rss", " https://rss.example.org/tt-rss/ ", "rss.example.org/tt-rss",
        "https://rss.example.org/tt-rss/api/", "https://rss.example.org/tt-rss/index.php#f=-4&c=0",
    })
    void addressIsCleanedUp(final String typed) throws TtrssException {
        assertEquals("https://rss.example.org/tt-rss", Settings.cleanUrl(typed));
    }

    @Test
    void whatCannotWorkIsExplained() {
        assertThrows(TtrssException.class, () -> Settings.cleanUrl("  "));
        assertThrows(TtrssException.class, () -> Settings.cleanUrl("HTTP://rss.example.org"));
        assertThrows(TtrssException.class,
                () -> Settings.read(new FakePreferences().with("url", "https://rss.example.org")));
    }

    @Test
    void base64MatchesJava() {
        final byte[] data = new byte[256];
        for (int length = 0; length < data.length; length++) {
            data[length] = (byte) (length * 37);
            final byte[] part = java.util.Arrays.copyOf(data, length);
            assertArrayEquals(part, java.util.Base64.getDecoder().decode(Base64.encode(part)));
        }
    }
}
