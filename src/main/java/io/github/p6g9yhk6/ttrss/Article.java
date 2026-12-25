package io.github.p6g9yhk6.ttrss;

/** An article in Tiny Tiny RSS. */
final class Article {
    final int id;
    final int feedId;
    final String title;
    final String link;
    final String author;
    final String feedTitle;
    /** Seconds since 1970. */
    final long updated;

    Article(final int id, final int feedId, final String title, final String link,
            final String author, final String feedTitle, final long updated) {
        this.id = id;
        this.feedId = feedId;
        this.title = title;
        this.link = link;
        this.author = author;
        this.feedTitle = feedTitle;
        this.updated = updated;
    }
}
