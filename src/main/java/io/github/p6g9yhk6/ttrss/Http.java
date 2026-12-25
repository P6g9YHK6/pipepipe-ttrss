package io.github.p6g9yhk6.ttrss;

import org.schabi.newpipe.extractor.downloader.Response;
import org.schabi.newpipe.extractor.exceptions.ExtractionException;

import java.io.IOException;
import java.util.List;
import java.util.Map;

/** The one request the client makes: PipePipe's downloader in the app, a stand-in in tests. */
interface Http {
    Response post(String url, Map<String, List<String>> headers, byte[] body)
            throws IOException, ExtractionException;
}
