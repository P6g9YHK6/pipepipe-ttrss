package io.github.p6g9yhk6.ttrss;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Application;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

import org.schabi.newpipe.extractor.exceptions.ExtractionException;
import org.schabi.newpipe.extractor.plugin.PluginPreferences;

import java.io.IOException;
import java.lang.ref.WeakReference;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/** The windows behind the two settings that are really buttons, on top of whatever screen of PipePipe is open. */
final class Dialogs implements Application.ActivityLifecycleCallbacks {
    private static final String TITLE = "Tiny Tiny RSS";
    private static final String CATEGORY = "Category for new channels";
    private static final String NONE = "Uncategorized";

    interface Loader<T> {
        T load() throws IOException, ExtractionException;
    }

    private final Application app;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final AtomicBoolean busy = new AtomicBoolean();
    private WeakReference<Activity> open = new WeakReference<>(null);

    Dialogs(final Application app) {
        this.app = app;
        app.registerActivityLifecycleCallbacks(this);
    }

    void test(final Loader<String> test) {
        load("testing the connection", test, this::report);
    }

    /** Lets the user pick one of the categories in Tiny Tiny RSS. */
    void chooseCategory(final Loader<List<Category>> categories, final PluginPreferences preferences) {
        load("loading the categories", categories, found -> {
            final Set<String> titles = new LinkedHashSet<>();
            titles.add(NONE);
            for (final Category category : found) {
                titles.add(category.title);
            }
            final String[] choices = titles.toArray(new String[0]);
            final String stored = preferences.getString(Library.CATEGORY);
            final String current = stored == null || stored.trim().isEmpty() ? NONE : stored.trim();
            int checked = -1;
            for (int i = 0; i < choices.length; i++) {
                if (choices[i].equalsIgnoreCase(current)) {
                    checked = i;
                }
            }
            final Activity activity = activity();
            if (activity == null) {
                return;
            }
            new AlertDialog.Builder(activity)
                    .setTitle(CATEGORY)
                    .setSingleChoiceItems(choices, checked, (dialog, which) -> {
                        preferences.putString(Library.CATEGORY, which == 0 ? "" : choices[which]);
                        toast("new channels go to " + choices[which]);
                        dialog.dismiss();
                    })
                    .setNegativeButton(android.R.string.cancel, null)
                    .show();
        });
    }

    private <T> void load(final String doing, final Loader<T> loader, final Consumer<T> show) {
        if (!busy.compareAndSet(false, true)) {
            return;
        }
        main.post(() -> toast(doing));
        new Thread(() -> {
            try {
                final T loaded = loader.load();
                main.post(() -> show.accept(loaded));
            } catch (final IOException e) {
                main.post(() -> report("✗ " + Diagnosis.explain(e)));
            } catch (final ExtractionException | RuntimeException e) {
                main.post(() -> report("✗ " + e.getMessage()));
            } finally {
                busy.set(false);
            }
        }, "TtrssDialog").start();
    }

    private void report(final String text) {
        final Activity activity = activity();
        if (activity == null) {
            Toast.makeText(app, text, Toast.LENGTH_LONG).show();
            return;
        }
        new AlertDialog.Builder(activity)
                .setTitle(TITLE)
                .setMessage(text)
                .setPositiveButton(android.R.string.ok, null)
                .setNeutralButton(android.R.string.copy, (dialog, button) ->
                        ((ClipboardManager) app.getSystemService(Context.CLIPBOARD_SERVICE))
                                .setPrimaryClip(ClipData.newPlainText(TITLE, text)))
                .show();
    }

    private void toast(final String text) {
        Toast.makeText(app, TITLE + ": " + text, Toast.LENGTH_SHORT).show();
    }

    /** @return the screen the user is looking at, null when PipePipe is in the background */
    private Activity activity() {
        final Activity activity = open.get();
        return activity == null || activity.isFinishing() || activity.isDestroyed() ? null : activity;
    }

    @Override
    public void onActivityResumed(final Activity activity) {
        open = new WeakReference<>(activity);
    }

    @Override
    public void onActivityPaused(final Activity activity) {
        if (open.get() == activity) {
            open = new WeakReference<>(null);
        }
    }

    @Override public void onActivityCreated(final Activity activity, final Bundle state) { }
    @Override public void onActivityStarted(final Activity activity) { }
    @Override public void onActivityStopped(final Activity activity) { }
    @Override public void onActivitySaveInstanceState(final Activity activity, final Bundle state) { }
    @Override public void onActivityDestroyed(final Activity activity) { }
}
