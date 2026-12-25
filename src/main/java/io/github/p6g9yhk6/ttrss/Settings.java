package io.github.p6g9yhk6.ttrss;

import org.schabi.newpipe.extractor.plugin.PluginPreferences;

/** What the user typed in the plugin settings, cleaned up. */
final class Settings {
    final String url;
    final String user;
    final String password;
    final String proxyUser;
    final String proxyPassword;

    Settings(final String url, final String user, final String password,
             final String proxyUser, final String proxyPassword) {
        this.url = url;
        this.user = user;
        this.password = password;
        this.proxyUser = proxyUser;
        this.proxyPassword = proxyPassword;
    }

    static Settings read(final PluginPreferences preferences) throws TtrssException {
        final String url = cleanUrl(text(preferences, "url"));
        final String user = text(preferences, "user");
        if (user.isEmpty()) {
            throw new TtrssException("The Tiny Tiny RSS user is missing in the plugin settings");
        }
        return new Settings(url, user, raw(preferences, "password"),
                text(preferences, "proxy_user"), raw(preferences, "proxy_password"));
    }

    /** Accepts what people paste: no scheme, a trailing slash, the address of the API itself. */
    static String cleanUrl(final String typed) throws TtrssException {
        String url = typed.trim();
        if (url.isEmpty()) {
            throw new TtrssException("The Tiny Tiny RSS address is missing in the plugin settings");
        }
        final int extra = firstOf(url, '#', '?');
        if (extra >= 0) {
            url = url.substring(0, extra);
        }
        if (!url.contains("://")) {
            url = "https://" + url;
        }
        if (url.regionMatches(true, 0, "http://", 0, 7)) {
            throw new TtrssException("PipePipe only allows https, the Tiny Tiny RSS address starts with http");
        }
        url = trimSlashes(url);
        for (final String ending : new String[]{"/index.php", "/api"}) {
            if (url.endsWith(ending)) {
                url = trimSlashes(url.substring(0, url.length() - ending.length()));
            }
        }
        return url;
    }

    private static int firstOf(final String text, final char a, final char b) {
        final int i = text.indexOf(a);
        final int j = text.indexOf(b);
        return i < 0 ? j : j < 0 ? i : Math.min(i, j);
    }

    private static String trimSlashes(final String text) {
        int end = text.length();
        while (end > 0 && text.charAt(end - 1) == '/') {
            end--;
        }
        return text.substring(0, end);
    }

    private static String text(final PluginPreferences preferences, final String key) {
        return raw(preferences, key).trim();
    }

    private static String raw(final PluginPreferences preferences, final String key) {
        final String value = preferences.getString(key);
        return value == null ? "" : value;
    }
}
