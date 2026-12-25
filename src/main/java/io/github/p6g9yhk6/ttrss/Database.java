package io.github.p6g9yhk6.ttrss;

import java.util.List;

/** PipePipe's own database. There is no plugin interface for the history, subscriptions and groups. */
interface Database {
    /** @return false as long as PipePipe has not created it */
    boolean ready() throws TtrssException;

    /** @return the rows, every value as text */
    List<String[]> query(String sql) throws TtrssException;

    /** @throws TtrssException when this version of the database is not known, so nothing may be written to it */
    void checkVersion() throws TtrssException;

    /** Runs all statements or, when one fails, none. */
    void write(List<String> statements) throws TtrssException;

    static String quote(final String text) {
        return "'" + text.replace("\0", "").replace("'", "''") + "'";
    }
}
