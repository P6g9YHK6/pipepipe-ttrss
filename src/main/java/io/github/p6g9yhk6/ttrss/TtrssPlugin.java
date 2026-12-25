package io.github.p6g9yhk6.ttrss;

import android.app.Application;
import android.util.Log;

import org.schabi.newpipe.extractor.NewPipe;
import org.schabi.newpipe.extractor.StreamingService;
import org.schabi.newpipe.extractor.plugin.PipePipePlugin;
import org.schabi.newpipe.extractor.plugin.PluginContext;

import java.util.Collections;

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
            Log.w("TtrssPlugin", "No application: videos are not marked as read", e);
        }
        final History history = app == null ? percent -> Collections.emptyMap()
                : new PipePipeHistory(Background.database(app), serviceId);
        final ReadMarks marks = new ReadMarks(context.getPreferences(), history);
        final Library library = new Library(context.getPreferences(),
                (url, headers, body) -> NewPipe.getDownloader().post(url, headers, body), marks);
        if (app != null) {
            Background.start(app, () -> marks.send(library));
        }
        return new TtrssService(serviceId, library);
    }
}
