package io.github.p6g9yhk6.ttrss;

import java.util.Map;

/** What was watched in PipePipe. */
interface History {
    /** @return the YouTube videos watched to at least this many percent, by video id */
    Map<String, Watched> watched(int percent) throws TtrssException;

    final class Watched {
        /** Changes when the video is watched again. */
        final String viewing;
        /** The channel of this plugin that lists the video in What's New, null when none does. */
        final String channel;

        Watched(final String viewing, final String channel) {
            this.viewing = viewing;
            this.channel = channel;
        }
    }
}
