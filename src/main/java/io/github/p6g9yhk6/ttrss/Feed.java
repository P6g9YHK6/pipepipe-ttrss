package io.github.p6g9yhk6.ttrss;

/** A feed of Tiny Tiny RSS. */
final class Feed {
    final int id;
    final String title;
    final String feedUrl;
    final int unread;
    /** 0 without one. */
    final int categoryId;

    Feed(final int id, final String title, final String feedUrl, final int unread, final int categoryId) {
        this.id = id;
        this.title = title;
        this.feedUrl = feedUrl;
        this.unread = unread;
        this.categoryId = categoryId;
    }
}
