package io.github.p6g9yhk6.ttrss;

import org.schabi.newpipe.extractor.downloader.Response;
import org.schabi.newpipe.extractor.exceptions.ExtractionException;
import org.schabi.newpipe.extractor.plugin.PluginPreferences;

import java.io.IOException;
import java.net.ConnectException;
import java.net.NoRouteToHostException;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.net.UnknownHostException;

import javax.net.ssl.SSLException;

/** Goes through everything the sync needs, one step after the other, and says where it stops. Syncs when all is well. Holds no password. */
final class Diagnosis {
    private final PluginPreferences preferences;
    private final Http http;
    private final Database database;
    private final Sync sync;
    private boolean ready = true;
    private final StringBuilder report = new StringBuilder();
    /** The last answer, whatever it was. */
    private Response response;

    interface Sync {
        int now() throws IOException, ExtractionException;
    }

    private Diagnosis(final PluginPreferences preferences, final Http http, final Database database,
                      final Sync sync) {
        this.preferences = preferences;
        this.http = http;
        this.database = database;
        this.sync = sync;
    }

    static String run(final PluginPreferences preferences, final Http http, final Database database,
                      final Sync sync) {
        final Diagnosis diagnosis = new Diagnosis(preferences, http, database, sync);
        diagnosis.server();
        diagnosis.pipePipe();
        if (diagnosis.ready) {
            diagnosis.sync();
        }
        return diagnosis.report.toString().trim();
    }

    private void server() {
        final Settings settings;
        try {
            settings = Settings.read(preferences);
        } catch (final TtrssException e) {
            failed("Settings", e.getMessage());
            return;
        }
        passed("Settings", settings.url + (settings.proxyUser.isEmpty() ? ", no proxy user" : ", with a proxy user"));

        final TtrssClient client = new TtrssClient(settings, (url, headers, body) -> {
            response = null;
            response = http.post(url, headers, body);
            return response;
        });
        try {
            client.logIn();
        } catch (final IOException e) {
            failed("Connection", explain(e));
            return;
        } catch (final ExtractionException | RuntimeException e) {
            loginFailed(settings, e);
            return;
        }
        passed("Connection", "the server answers");
        passed("Sign-in", "as " + settings.user);

        try {
            int channels = 0;
            int unread = 0;
            int others = 0;
            for (final Feed feed : client.feeds()) {
                if (YouTube.channelOfFeed(feed.feedUrl) == null) {
                    others++;
                } else {
                    channels++;
                    unread += feed.unread;
                }
            }
            final String found = channels + " YouTube, " + unread + " unread videos, " + others + " other feeds";
            if (channels == 0) {
                failed("Feeds", found + ". There is nothing to show until Tiny Tiny RSS has a YouTube channel");
            } else {
                passed("Feeds", found);
            }
            category(client);
        } catch (final IOException e) {
            failed("Feeds", explain(e));
        } catch (final ExtractionException | RuntimeException e) {
            failed("Feeds", String.valueOf(e.getMessage()));
        }
    }

    private void category(final TtrssClient client) throws IOException, ExtractionException {
        final String title = preferences.getString(Library.CATEGORY);
        if (title == null || title.trim().isEmpty()) {
            return;
        }
        for (final Category category : client.categories()) {
            if (category.title.equalsIgnoreCase(title.trim())) {
                passed("Category for new channels", category.title);
                return;
            }
        }
        failed("Category for new channels", "Tiny Tiny RSS has none named \"" + title.trim() + "\"");
    }

    private void loginFailed(final Settings settings, final Exception e) {
        final String message = String.valueOf(e.getMessage());
        if (response == null) {
            failed("Connection", message);
            return;
        }
        final int code = response.responseCode();
        if (code == 401 || code == 403) {
            passed("Connection", "the server answers");
            failed("Proxy", message + " (" + code + ")");
        } else if (code != 200) {
            passed("Connection", "the server answers");
            failed("Tiny Tiny RSS API", message + " (" + code + ")");
        } else if (TtrssClient.isApiAnswer(response)) {
            passed("Connection", "the server answers");
            failed("Sign-in", message);
        } else {
            passed("Connection", "the server answers");
            failed("Tiny Tiny RSS API", message + sentElsewhere(settings));
        }
    }

    /** A sign-in page usually lives under another address. */
    private String sentElsewhere(final Settings settings) {
        try {
            final String asked = URI.create(settings.url).getHost();
            final URI answered = URI.create(response.latestUrl());
            return asked == null || asked.equalsIgnoreCase(answered.getHost())
                    ? "" : ". The request was sent on to " + answered.getHost();
        } catch (final RuntimeException e) {
            return "";
        }
    }

    private void pipePipe() {
        try {
            if (!database.ready()) {
                failed("PipePipe", "its database is not there yet");
                return;
            }
            database.checkVersion();
            passed("PipePipe", "subscriptions can be synced");
        } catch (final TtrssException e) {
            failed("PipePipe", e.getMessage());
        }
    }

    private void sync() {
        try {
            passed("Sync", sync.now() + " channels in PipePipe");
        } catch (final IOException e) {
            failed("Sync", explain(e));
        } catch (final ExtractionException | RuntimeException e) {
            failed("Sync", String.valueOf(e.getMessage()));
        }
    }

    static String explain(final IOException e) {
        final String detail = " (" + e.getClass().getSimpleName() + ": " + e.getMessage() + ")";
        for (Throwable cause = e; cause != null; cause = cause.getCause()) {
            if (cause instanceof UnknownHostException) {
                return "the name of the server was not found. Check the address, the internet connection, DNS or VPN"
                        + detail;
            }
            if (cause instanceof SSLException) {
                return "no secure connection. The certificate must be valid, for this name, and trusted by Android"
                        + detail;
            }
            if (cause instanceof SocketTimeoutException) {
                return "no answer in time. The server may be off, or only reachable from another network" + detail;
            }
            if (cause instanceof ConnectException || cause instanceof NoRouteToHostException) {
                return "nothing answers there. Check the address and port, and that the server is on" + detail;
            }
        }
        return "the request failed" + detail;
    }

    private void passed(final String step, final String detail) {
        report.append("✓ ").append(step).append(": ").append(detail).append("\n\n");
    }

    private void failed(final String step, final String detail) {
        ready = false;
        report.append("✗ ").append(step).append(": ").append(detail).append("\n\n");
    }
}
