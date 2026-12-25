package io.github.p6g9yhk6.ttrss;

/** A feed in Tiny Tiny RSS. */
final class Feed {
    final int id;
    final String title;
    final String feedUrl;
    final int unread;

    Feed(final int id, final String title, final String feedUrl, final int unread) {
        this.id = id;
        this.title = title;
        this.feedUrl = feedUrl;
        this.unread = unread;
    }
}
