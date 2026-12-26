package io.github.p6g9yhk6.ttrss;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.schabi.newpipe.extractor.plugin.PluginPackage;
import org.schabi.newpipe.extractor.plugin.PluginRepository;

/** What packages/ offers goes through PipePipe's own checks, as at an installation. */
class PublishedPackageTest {
    private static final String ADDRESS =
            "https://raw.githubusercontent.com/P6g9YHK6/pipepipe-ttrss/main/packages/index.json";

    @Test
    void pipePipeAcceptsIt() throws Exception {
        final var repository = PluginRepository.parse(ADDRESS, Files.readString(Path.of("packages/index.json")));
        assertEquals(1, repository.getPlugins().size());
        final var entry = repository.getPlugins().get(0);
        final String url = entry.getPackageUrl();
        final File file = new File("packages", url.substring(url.lastIndexOf('/') + 1));
        PluginPackage.verify(file, entry.getSha256(), entry.getSignature(), entry.getPublicKey());
        assertTrue(entry.isApiCompatible());
        final var manifest = PluginPackage.readManifest(file);
        assertEquals(entry.getPluginId(), manifest.getPluginId());
        assertEquals(entry.getVersionCode(), manifest.getVersionCode());
    }
}
