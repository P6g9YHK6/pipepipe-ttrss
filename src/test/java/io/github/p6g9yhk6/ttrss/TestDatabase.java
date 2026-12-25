package io.github.p6g9yhk6.ttrss;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/** The tables the plugin uses, as in version 902 of PipePipe's database, in memory. */
final class TestDatabase implements Database {
    private final Connection connection;
    boolean ready = true;
    boolean refuse;
    boolean unknown;
    int writes;

    TestDatabase() {
        try {
            connection = DriverManager.getConnection("jdbc:sqlite::memory:");
        } catch (final SQLException e) {
            throw new IllegalStateException(e);
        }
        run("pragma foreign_keys = on",
            "create table subscriptions (uid integer primary key autoincrement not null, service_id integer not null,"
                + " url text, name text, avatar_url text, subscriber_count integer, description text,"
                + " notification_mode integer not null)",
            "create unique index i1 on subscriptions (service_id, url)",
            "create table streams (uid integer primary key autoincrement not null, service_id integer not null,"
                + " url text not null, duration integer not null)",
            "create table stream_history (stream_id integer not null, access_date integer not null,"
                + " repeat_count integer not null, primary key (stream_id, access_date))",
            "create table stream_state (stream_id integer not null primary key, progress_time integer not null)",
            "create table feed (stream_id integer not null, subscription_id integer not null"
                + " references subscriptions (uid) on delete cascade, primary key (stream_id, subscription_id))",
            "create table feed_group (uid integer primary key autoincrement not null, name text not null,"
                + " icon_id integer not null, sort_order integer not null)",
            "create table feed_group_subscription_join (group_id integer not null references feed_group (uid)"
                + " on delete cascade, subscription_id integer not null references subscriptions (uid)"
                + " on delete cascade, primary key (group_id, subscription_id))");
    }

    void run(final String... statements) {
        try (Statement statement = connection.createStatement()) {
            for (final String sql : statements) {
                statement.execute(sql);
            }
        } catch (final SQLException e) {
            throw new IllegalStateException(e);
        }
    }

    /** @return the rows as "a|b, c|d" */
    String text(final String sql) {
        return query(sql).stream().map(row -> String.join("|", row)).collect(Collectors.joining(", "));
    }

    @Override
    public boolean ready() {
        return ready;
    }

    @Override
    public List<String[]> query(final String sql) {
        final List<String[]> rows = new ArrayList<>();
        try (Statement statement = connection.createStatement(); ResultSet result = statement.executeQuery(sql)) {
            while (result.next()) {
                final String[] row = new String[result.getMetaData().getColumnCount()];
                for (int i = 0; i < row.length; i++) {
                    row[i] = result.getString(i + 1);
                }
                rows.add(row);
            }
        } catch (final SQLException e) {
            throw new IllegalStateException(e);
        }
        return rows;
    }

    @Override
    public void checkVersion() throws TtrssException {
        if (unknown) {
            throw new TtrssException("unknown version");
        }
    }

    @Override
    public void write(final List<String> statements) throws TtrssException {
        if (refuse) {
            throw new TtrssException("disk full");
        }
        writes++;
        run(statements.toArray(new String[0]));
    }
}
