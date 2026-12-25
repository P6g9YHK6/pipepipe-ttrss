package io.github.p6g9yhk6.ttrss;

import android.app.Application;
import android.os.FileObserver;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.widget.Toast;

import org.schabi.newpipe.extractor.exceptions.ExtractionException;

import java.io.File;
import java.io.IOException;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/** Runs the plugin's work while PipePipe is alive: shortly after its database changed. */
final class Background {
    private static final String TAG = "TtrssPlugin";
    private static final String DATABASE = "newpipe.db";
    /** PipePipe writes several times in a row, for example when a video starts. */
    private static final long SETTLE_SECONDS = 2;
    private static final long RETRY_SECONDS = 300;
    /** Android forgets an observer nobody holds on to. */
    private static Background running;

    interface Work {
        void run() throws IOException, ExtractionException;
    }

    private final Application app;
    private final Work work;
    private final ScheduledExecutorService thread = Executors.newSingleThreadScheduledExecutor(task -> {
        final Thread t = new Thread(task, TAG);
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        return t;
    });
    private final AtomicBoolean waiting = new AtomicBoolean();
    private final Set<String> told = new HashSet<>();
    private final FileObserver observer;

    private Background(final Application app, final Work work) {
        this.app = app;
        this.work = work;
        this.observer = observe(app.getDatabasePath(DATABASE).getParentFile());
    }

    static void start(final Application app, final Work work) {
        running = new Background(app, work);
        running.observer.startWatching();
        running.soon();
    }

    /** The plugin interface has no context, and none is needed for anything but this class. */
    static Application app() throws ReflectiveOperationException {
        return (Application) Class.forName("android.app.ActivityThread").getMethod("currentApplication").invoke(null);
    }

    static File database(final Application app) {
        return app.getDatabasePath(DATABASE);
    }

    // the replacement needs Android 10
    @SuppressWarnings("deprecation")
    private FileObserver observe(final File folder) {
        return new FileObserver(folder.getPath(), FileObserver.MODIFY) {
            @Override
            public void onEvent(final int event, final String file) {
                // the database itself and its journal, not the shared memory file that reading touches
                if (file != null && file.startsWith(DATABASE) && !file.endsWith("-shm")) {
                    soon();
                }
            }
        };
    }

    private void soon() {
        if (waiting.compareAndSet(false, true)) {
            thread.schedule(this::run, SETTLE_SECONDS, TimeUnit.SECONDS);
        }
    }

    private void run() {
        waiting.set(false);
        try {
            work.run();
        } catch (final IOException e) {
            Log.i(TAG, "Server not reachable, trying again later: " + e);
            thread.schedule(this::soon, RETRY_SECONDS, TimeUnit.SECONDS);
        } catch (final Exception e) {
            Log.w(TAG, "Sync failed", e);
            tell(e.getMessage());
        }
    }

    /** Each problem once, until PipePipe is started again. */
    private void tell(final String problem) {
        if (problem != null && told.add(problem)) {
            new Handler(Looper.getMainLooper()).post(() ->
                    Toast.makeText(app, "Tiny Tiny RSS: " + problem, Toast.LENGTH_LONG).show());
        }
    }
}
