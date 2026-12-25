package io.github.p6g9yhk6.ttrss;

import org.schabi.newpipe.extractor.NewPipe;
import org.schabi.newpipe.extractor.StreamingService;
import org.schabi.newpipe.extractor.plugin.PipePipePlugin;
import org.schabi.newpipe.extractor.plugin.PluginContext;

import javax.annotation.Nonnull;

/** Entry point named in plugin.json. */
public final class TtrssPlugin implements PipePipePlugin {
    @Nonnull
    @Override
    public StreamingService createService(final int serviceId, @Nonnull final PluginContext context) {
        final Library library = new Library(context.getPreferences(),
                (url, headers, body) -> NewPipe.getDownloader().post(url, headers, body));
        return new TtrssService(serviceId, library);
    }
}
