package io.github.p6g9yhk6.ttrss;

import org.schabi.newpipe.extractor.exceptions.ExtractionException;

/** A problem with Tiny Tiny RSS or the settings, worded for the user. */
final class TtrssException extends ExtractionException {
    private static final long serialVersionUID = 1L;

    TtrssException(final String message) {
        super(message);
    }

    TtrssException(final String message, final Throwable cause) {
        super(message, cause);
    }
}
