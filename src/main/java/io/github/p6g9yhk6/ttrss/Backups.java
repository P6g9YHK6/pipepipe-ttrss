package io.github.p6g9yhk6.ttrss;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Date;
import java.util.Locale;

/** Subscriptions and groups as they were before the plugin removed any: the very first ones, and the last nine. */
final class Backups implements Sync.Backup {
    private static final int KEPT = 10;
    private final File folder;

    Backups(final File folder) {
        this.folder = folder;
    }

    @Override
    public void save(final String export) throws IOException {
        if (!folder.isDirectory() && !folder.mkdirs()) {
            throw new IOException("Cannot create " + folder);
        }
        final String name = "subscriptions-" + new SimpleDateFormat("yyyyMMdd-HHmmss-SSS", Locale.ROOT)
                .format(new Date()) + ".json";
        try (OutputStream out = new FileOutputStream(new File(folder, name))) {
            out.write(export.getBytes(StandardCharsets.UTF_8));
        }
        final File[] all = folder.listFiles((dir, file) -> file.startsWith("subscriptions-"));
        if (all != null) {
            Arrays.sort(all);
            for (int i = 1; i <= all.length - KEPT; i++) {
                if (!all[i].delete()) {
                    throw new IOException("Cannot delete " + all[i]);
                }
            }
        }
    }
}
