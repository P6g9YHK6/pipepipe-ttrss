package io.github.p6g9yhk6.ttrss;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;

import javax.net.ssl.SSLHandshakeException;

class DiagnosisTest {
    private final FakeServer server = new FakeServer()
            .feed(1, "A", "https://www.youtube.com/feeds/videos.xml?channel_id=UCa", 3)
            .feed(2, "Blog", "https://example.org/feed", 5);
    private final FakePreferences preferences = new FakePreferences().with("url", "rss.example.org").with("user", "me")
            .with("password", "secret1").with("proxy_user", "gate").with("proxy_password", "secret2");
    private final TestDatabase database = new TestDatabase();
    private String syncProblem;
    private int synced;

    /** @return the report, after checking that no password is in it */
    private String run(final Http http) {
        final String report = Diagnosis.run(preferences, http, database, () -> {
            synced++;
            if (syncProblem != null) {
                throw new TtrssException(syncProblem);
            }
            return 1;
        });
        assertFalse(report.contains("secret"), report);
        return report;
    }

    /** @return the name of the only step that failed */
    private static String failed(final String report) {
        assertEquals(report.indexOf('✗'), report.lastIndexOf('✗'), report);
        assertTrue(report.contains("✗"), report);
        return report.substring(report.indexOf('✗') + 2).split(":")[0];
    }

    private String failing(final IOException e) {
        final String report = run((url, headers, body) -> {
            throw e;
        });
        assertEquals("Connection", failed(report));
        return report;
    }

    @Test
    void everythingWorks() {
        final String report = run(server);
        assertFalse(report.contains("✗"), report);
        assertTrue(report.contains("Sync: 1 channels"), report);
        assertTrue(report.contains("1 YouTube, 3 unread videos, 1 other feeds"), report);
    }

    @Test
    void theNetworkIsExplained() {
        assertTrue(failing(new UnknownHostException("rss.example.org")).contains("not found"));
        assertTrue(failing(new SSLHandshakeException("Trust anchor")).contains("certificate"));
        assertTrue(failing(new SocketTimeoutException("timeout")).contains("in time"));
        assertTrue(failing(new ConnectException("refused")).contains("nothing answers"));
        assertTrue(failing(new IOException("wrapped", new UnknownHostException("x"))).contains("not found"));
    }

    @Test
    void missingSettings() {
        preferences.with("url", "");
        assertEquals("Settings", failed(run(server)));
    }

    @Test
    void theProxyRefuses() {
        server.status = 401;
        assertEquals("Proxy", failed(run(server)));
    }

    @Test
    void anotherWebsiteAnswers() {
        server.status = 404;
        assertEquals("Tiny Tiny RSS API", failed(run(server)));
        server.status = 200;
        server.page = "<html>Sign in</html>";
        assertEquals("Tiny Tiny RSS API", failed(run(server)));
    }

    @Test
    void aSignInPageElsewhereIsNamed() {
        final String report = run((url, headers, body) -> new org.schabi.newpipe.extractor.downloader.Response(
                200, "", java.util.Collections.emptyMap(), "<html>", new byte[0], "https://auth.example.org/login"));
        assertEquals("Tiny Tiny RSS API", failed(report));
        assertTrue(report.contains("auth.example.org"), report);
    }

    @Test
    void theSignInIsRefused() {
        server.loginError = "LOGIN_ERROR";
        assertEquals("Sign-in", failed(run(server)));
        server.loginError = "API_DISABLED";
        assertTrue(run(server).contains("Sign-in: API access is off"));
    }

    @Test
    void theCategoryIsMissing() {
        preferences.with("category", "Nope");
        assertEquals("Category for new channels", failed(run(server)));
    }

    @Test
    void noChannels() {
        assertEquals("Feeds", failed(run(new FakeServer())));
    }

    @Test
    void anUnknownPipePipe() {
        database.unknown = true;
        assertEquals("PipePipe", failed(run(server)));
    }

    @Test
    void aFailedSyncIsShown() {
        syncProblem = "2 channels could not be added";
        final String report = run(server);
        assertEquals("Sync", failed(report));
        assertTrue(report.contains(syncProblem), report);
    }

    @Test
    void nothingIsSyncedAfterAFailure() {
        server.loginError = "LOGIN_ERROR";
        run(server);
        assertEquals(0, synced);
    }
}
