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
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;

/** Runs the plugin's work while PipePipe is alive: at the start, after its database changed, and now and then. */
final class Background {
    private static final String TAG = "TtrssPlugin";
    /** PipePipe writes several times in a row, for example when a video starts. */
    private static final long SETTLE_SECONDS = 2;
    private static final long RETRY_SECONDS = 300;
    private static final long REPEAT_SECONDS = 1800;
    /** Android forgets an observer nobody holds on to. */
    private static Background running;

    interface Work {
        /** @return whether there is more to do right away */
        boolean run() throws IOException, ExtractionException;
    }

    private final Application app;
    private final BooleanSupplier workedBefore;
    private final Work[] all;
    private final ScheduledExecutorService thread = Executors.newSingleThreadScheduledExecutor(task -> {
        final Thread t = new Thread(task, TAG);
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        return t;
    });
    private final AtomicBoolean waiting = new AtomicBoolean();
    private final Set<String> told = new HashSet<>();
    private final FileObserver observer;

    private Background(final Application app, final BooleanSupplier workedBefore, final Work... all) {
        this.app = app;
        this.workedBefore = workedBefore;
        this.all = all;
        this.observer = observe(app.getDatabasePath(AndroidDatabase.NAME).getParentFile());
    }

    /** @param workedBefore being offline is only reported while this says no */
    static Background start(final Application app, final BooleanSupplier workedBefore, final Work... all) {
        running = new Background(app, workedBefore, all);
        running.observer.startWatching();
        running.thread.scheduleWithFixedDelay(running::soon, 0, REPEAT_SECONDS, TimeUnit.SECONDS);
        return running;
    }

    /** Ends the work of the last {@link #start}, if any. */
    static void stop() {
        if (running != null) {
            running.observer.stopWatching();
            running.thread.shutdownNow();
            running = null;
        }
    }

    /** The plugin interface has no context, and none is needed for anything but this class. */
    static Application app() throws ReflectiveOperationException {
        return (Application) Class.forName("android.app.ActivityThread").getMethod("currentApplication").invoke(null);
    }

    // the replacement needs Android 10
    @SuppressWarnings("deprecation")
    private FileObserver observe(final File folder) {
        return new FileObserver(folder.getPath(), FileObserver.MODIFY) {
            @Override
            public void onEvent(final int event, final String file) {
                // the database itself and its journal, not the shared memory file that reading touches
                if (file != null && file.startsWith(AndroidDatabase.NAME) && !file.endsWith("-shm")) {
                    soon();
                }
            }
        };
    }

    void soon() {
        if (waiting.compareAndSet(false, true)) {
            try {
                thread.schedule(this::run, SETTLE_SECONDS, TimeUnit.SECONDS);
            } catch (final RejectedExecutionException e) {
                // stopped
            }
        }
    }

    private void run() {
        waiting.set(false);
        for (final Work work : all) {
            try {
                if (work.run()) {
                    soon();
                }
            } catch (final IOException e) {
                Log.i(TAG, "Trying again later: " + e);
                if (!thread.isShutdown()) {
                    thread.schedule(this::soon, RETRY_SECONDS, TimeUnit.SECONDS);
                }
                if (!workedBefore.getAsBoolean()) {
                    tell(Diagnosis.explain(e));
                }
            } catch (final Exception e) {
                Log.w(TAG, "Sync failed", e);
                tell(e.getMessage());
            }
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
