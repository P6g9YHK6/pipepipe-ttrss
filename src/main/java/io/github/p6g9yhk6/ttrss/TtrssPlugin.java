package io.github.p6g9yhk6.ttrss;

import android.app.Application;
import android.util.Log;

import org.schabi.newpipe.extractor.NewPipe;
import org.schabi.newpipe.extractor.StreamingService;
import org.schabi.newpipe.extractor.plugin.PipePipePlugin;
import org.schabi.newpipe.extractor.plugin.PluginContext;
import org.schabi.newpipe.extractor.plugin.PluginPreferences;

import java.io.File;

import javax.annotation.Nonnull;

/** Entry point named in plugin.json. */
public final class TtrssPlugin implements PipePipePlugin {
    // PipePipe has no buttons for plugins, so these are switches: flipping one either way is a tap
    static final String TEST = "test";
    static final String CHOOSE_CATEGORY = "choose_category";
    /** What runs for the service already made: asked again, PipePipe gets it, not a second one beside it. */
    private static Library made;
    private static int madeFor;

    @Nonnull
    @Override
    public StreamingService createService(final int serviceId, @Nonnull final PluginContext context) {
        synchronized (TtrssPlugin.class) {
            if (made != null && madeFor == serviceId) {
                return new TtrssService(serviceId, made);
            }
            Background.stop();
            AndroidPreferences.forgetListeners();
            made = create(serviceId, context);
            madeFor = serviceId;
            return new TtrssService(serviceId, made);
        }
    }

    private static Library create(final int serviceId, final PluginContext context) {
        Application app = null;
        try {
            app = Background.app();
        } catch (final ReflectiveOperationException e) {
            Log.w("TtrssPlugin", "No application: nothing is synced", e);
        }
        final PluginPreferences preferences = app == null ? context.getPreferences()
                : new AndroidPreferences(app, context.getPluginId(), context.getPreferences());
        // PipePipe stores the value when it first shows a switch, which must not look like a tap
        for (final String button : new String[]{TEST, CHOOSE_CATEGORY}) {
            preferences.putBoolean(button, preferences.getBoolean(button));
        }
        final Http http = (url, headers, body) -> NewPipe.getDownloader().post(url, headers, body);
        final Database database = app == null ? AndroidDatabase.NONE : new AndroidDatabase(app);
        final ReadMarks marks = new ReadMarks(preferences, new PipePipeHistory(database, serviceId));
        final Library library = new Library(preferences, http, marks);
        if (app != null) {
            final File shared = app.getExternalFilesDir(null);
            final Sync sync = new Sync(serviceId, preferences, database, library,
                    new Backups(new File(shared == null ? app.getFilesDir() : shared, "ttrss-backups")));
            final ChannelDetails details = new ChannelDetails(serviceId, preferences, database,
                    YouTubeSource::details, () -> System.currentTimeMillis() / 1000);
            final Background background = Background.start(app, sync::workedBefore,
                    () -> {
                        marks.send(library);
                        return false;
                    }, () -> {
                        sync.run();
                        return false;
                    }, details::run);
            final Dialogs dialogs = new Dialogs(app);
            preferences.addChangeListener(key -> {
                if (TEST.equals(key)) {
                    dialogs.test(() -> Diagnosis.run(preferences, http, database, sync::now));
                } else if (CHOOSE_CATEGORY.equals(key)) {
                    dialogs.chooseCategory(library::categories, preferences);
                }
                if (Library.isSetting(key)) {
                    background.soon();
                }
            });
        }
        return library;
    }
}
