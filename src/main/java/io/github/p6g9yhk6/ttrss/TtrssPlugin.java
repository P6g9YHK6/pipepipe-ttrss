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
    @Nonnull
    @Override
    public StreamingService createService(final int serviceId, @Nonnull final PluginContext context) {
        Application app = null;
        try {
            app = Background.app();
        } catch (final ReflectiveOperationException e) {
            Log.w("TtrssPlugin", "No application: nothing is synced", e);
        }
        final PluginPreferences preferences = context.getPreferences();
        final Database database = app == null ? AndroidDatabase.NONE : new AndroidDatabase(app);
        final ReadMarks marks = new ReadMarks(preferences, new PipePipeHistory(database, serviceId));
        final Library library = new Library(preferences,
                (url, headers, body) -> NewPipe.getDownloader().post(url, headers, body), marks);
        if (app != null) {
            final File shared = app.getExternalFilesDir(null);
            final Sync sync = new Sync(serviceId, preferences, database, library,
                    new Backups(new File(shared == null ? app.getFilesDir() : shared, "ttrss-backups")));
            final Background background = Background.start(app, () -> marks.send(library), sync::run);
            preferences.addChangeListener(key -> {
                if (Library.isSetting(key)) {
                    background.soon();
                }
            });
        }
        return new TtrssService(serviceId, library);
    }
}
