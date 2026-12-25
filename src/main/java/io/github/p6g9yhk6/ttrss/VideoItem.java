package io.github.p6g9yhk6.ttrss;

import org.schabi.newpipe.extractor.ListExtractor.InfoItemsPage;
import org.schabi.newpipe.extractor.ServiceList;
import org.schabi.newpipe.extractor.localization.DateWrapper;
import org.schabi.newpipe.extractor.stream.StreamInfoItem;
import org.schabi.newpipe.extractor.stream.StreamInfoItemExtractor;
import org.schabi.newpipe.extractor.stream.StreamInfoItemsCollector;
import org.schabi.newpipe.extractor.stream.StreamType;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;

/** An unread article shown as a video of PipePipe's own YouTube service. */
final class VideoItem implements StreamInfoItemExtractor {
    private final Article article;
    private final String id;

    private VideoItem(final Article article) {
        this.article = article;
        this.id = YouTube.videoId(article.link);
    }

    static InfoItemsPage<StreamInfoItem> page(final List<Article> articles) {
        final StreamInfoItemsCollector collector =
                new StreamInfoItemsCollector(ServiceList.YouTube.getServiceId());
        for (final Article article : articles) {
            collector.commit(new VideoItem(article));
        }
        return new InfoItemsPage<>(collector, null);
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
        return null;
    }

    /**
     * Tiny Tiny RSS gives the date a video was last edited. Marked as approximate, so that
     * PipePipe keeps the exact one when it knows it.
     */
    @Override
    public DateWrapper getUploadDate() {
        return new DateWrapper(OffsetDateTime.ofInstant(Instant.ofEpochSecond(article.updated), ZoneOffset.UTC), true);
    }

    @Override
    public boolean isShortFormContent() {
        return YouTube.isShort(article.link);
    }
}
