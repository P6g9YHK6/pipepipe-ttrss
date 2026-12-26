package io.github.p6g9yhk6.ttrss;

import org.schabi.newpipe.extractor.ListExtractor.InfoItemsPage;
import org.schabi.newpipe.extractor.Page;
import org.schabi.newpipe.extractor.ServiceList;
import org.schabi.newpipe.extractor.localization.DateWrapper;
import org.schabi.newpipe.extractor.stream.StreamInfoItem;
import org.schabi.newpipe.extractor.stream.StreamInfoItemExtractor;
import org.schabi.newpipe.extractor.stream.StreamInfoItemsCollector;
import org.schabi.newpipe.extractor.stream.StreamType;

import java.text.DateFormat;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Collections;
import java.util.Date;
import java.util.List;

/** An article shown as a video of PipePipe's own YouTube service. */
final class VideoItem implements StreamInfoItemExtractor {
    private final Article article;
    private final boolean unread;
    private final String id;

    private VideoItem(final Article article, final boolean unread) {
        this.article = article;
        this.unread = unread;
        this.id = YouTube.videoId(article.link);
    }

    static InfoItemsPage<StreamInfoItem> page(final List<Article> unread) {
        return page(unread, Collections.emptyList(), null);
    }

    static InfoItemsPage<StreamInfoItem> page(final List<Article> unread, final List<Article> read, final Page next) {
        final StreamInfoItemsCollector collector =
                new StreamInfoItemsCollector(ServiceList.YouTube.getServiceId());
        for (final Article article : unread) {
            collector.commit(new VideoItem(article, true));
        }
        for (final Article article : read) {
            collector.commit(new VideoItem(article, false));
        }
        return new InfoItemsPage<>(collector, next);
    }

    @Override
    public String getName() {
        return article.title;
    }

    @Override
    public String getUrl() {
        return YouTube.video(id);
    }

    @Override
    public String getThumbnailUrl() {
        return YouTube.thumbnail(id);
    }

    @Override
    public StreamType getStreamType() {
        return StreamType.VIDEO_STREAM;
    }

    @Override
    public long getDuration() {
        return -1;
    }

    @Override
    public long getViewCount() {
        return -1;
    }

    @Override
    public String getUploaderName() {
        return article.author.isEmpty() ? article.feedTitle : article.author;
    }

    @Override
    public String getTextualUploadDate() {
        return unread ? null : DateFormat.getDateInstance(DateFormat.MEDIUM).format(new Date(article.updated * 1000));
    }

    /**
     * Tiny Tiny RSS gives the date a video was last edited. Marked as approximate, so that
     * PipePipe keeps the exact one when it knows it.
     *
     * <p>A read video has none: PipePipe puts every dated video of a channel in What's New.</p>
     */
    @Override
    public DateWrapper getUploadDate() {
        return !unread ? null : new DateWrapper(OffsetDateTime.ofInstant(Instant.ofEpochSecond(article.updated), ZoneOffset.UTC), true);
    }

    @Override
    public boolean isShortFormContent() {
        return YouTube.isShort(article.link);
    }
}
