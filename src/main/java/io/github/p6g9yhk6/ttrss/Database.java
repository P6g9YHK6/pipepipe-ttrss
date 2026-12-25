package io.github.p6g9yhk6.ttrss;

import java.util.List;

/** PipePipe's own database. There is no plugin interface for the history, subscriptions and groups. */
interface Database {
    /** @return false as long as PipePipe has not created it */
    boolean ready() throws TtrssException;

    /** @return the rows, every value as text */
    List<String[]> query(String sql) throws TtrssException;

    /** Runs all statements or, when one fails, none. Refuses versions of the database it does not know. */
    void write(List<String> statements) throws TtrssException;

    static String quote(final String text) {
        return "'" + text.replace("\0", "").replace("'", "''") + "'";
    }
}
