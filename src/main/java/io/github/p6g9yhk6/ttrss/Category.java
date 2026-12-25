package io.github.p6g9yhk6.ttrss;

/** A feed category of Tiny Tiny RSS. */
final class Category {
    final int id;
    final String title;
    final int order;

    Category(final int id, final String title, final int order) {
        this.id = id;
        this.title = title;
        this.order = order;
    }
}
