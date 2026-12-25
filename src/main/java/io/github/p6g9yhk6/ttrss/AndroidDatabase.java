package io.github.p6g9yhk6.ttrss;

import android.app.Application;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteException;

import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Reads through a connection of its own, and writes through the one of PipePipe: its screens only
 * notice changes made there.
 */
final class AndroidDatabase implements Database {
    static final String NAME = "newpipe.db";
    /** PipePipe 5.7.1. Another version may mean other tables, so nothing is written to it. */
    private static final int KNOWN_VERSION = 902;

    private final Application app;
    private final File file;

    AndroidDatabase(final Application app) {
        this.app = app;
        this.file = app.getDatabasePath(NAME);
    }

    @Override
    public boolean ready() throws TtrssException {
        return file.exists() && version() > 0;
    }

    @Override
    public List<String[]> query(final String sql) throws TtrssException {
        final List<String[]> rows = new ArrayList<>();
        try (SQLiteDatabase db = SQLiteDatabase.openDatabase(file.getPath(), null, SQLiteDatabase.OPEN_READONLY);
             Cursor cursor = db.rawQuery(sql, null)) {
            while (cursor.moveToNext()) {
                final String[] row = new String[cursor.getColumnCount()];
                for (int i = 0; i < row.length; i++) {
                    row[i] = cursor.getString(i);
                }
                rows.add(row);
            }
        } catch (final SQLiteException e) {
            throw new TtrssException("The database of PipePipe could not be read: " + e.getMessage(), e);
        }
        return rows;
    }

    private int version() throws TtrssException {
        return Integer.parseInt(query("pragma user_version").get(0)[0]);
    }

    @Override
    public void checkVersion() throws TtrssException {
        final int version = version();
        if (version != KNOWN_VERSION) {
            throw new TtrssException("This PipePipe version is not known yet (database " + version
                    + "): subscriptions are not synced until the plugin is updated");
        }
        try {
            new Connection();
        } catch (final ReflectiveOperationException | RuntimeException e) {
            throw new TtrssException("This PipePipe version is not known yet:"
                    + " subscriptions are not synced until the plugin is updated", e);
        }
    }

    @Override
    public void write(final List<String> statements) throws TtrssException {
        checkVersion();
        try {
            new Connection().run(statements);
        } catch (final ReflectiveOperationException | RuntimeException e) {
            throw new TtrssException("Subscriptions could not be written to PipePipe", e);
        }
    }

    /** PipePipe's own connection. Fails when a new PipePipe has it in another place. */
    private final class Connection {
        private final Object room;
        private final Object connection;
        private final Method execute;
        private final Method transaction;

        Connection() throws ReflectiveOperationException {
            final Class<?> manager = Class.forName("org.schabi.newpipe.local.feed.FeedDatabaseManager");
            final Field field = manager.getDeclaredField("database");
            field.setAccessible(true);
            room = field.get(manager.getConstructor(Context.class).newInstance(app));
            connection = Class.forName("androidx.sqlite.db.SupportSQLiteOpenHelper").getMethod("getWritableDatabase")
                    .invoke(room.getClass().getMethod("getOpenHelper").invoke(room));
            execute = Class.forName("androidx.sqlite.db.SupportSQLiteDatabase").getMethod("execSQL", String.class);
            transaction = room.getClass().getMethod("runInTransaction", Runnable.class);
        }

        void run(final List<String> statements) throws ReflectiveOperationException {
            transaction.invoke(room, (Runnable) () -> {
                try {
                    for (final String statement : statements) {
                        execute.invoke(connection, statement);
                    }
                } catch (final ReflectiveOperationException e) {
                    throw new IllegalStateException(e);
                }
            });
        }
    }

    /** For the moments before PipePipe gave the plugin anything to work with. */
    static final Database NONE = new Database() {
        @Override
        public boolean ready() {
            return false;
        }

        @Override
        public List<String[]> query(final String sql) {
            return Collections.emptyList();
        }

        @Override
        public void checkVersion() {
        }

        @Override
        public void write(final List<String> statements) {
        }
    };
}
