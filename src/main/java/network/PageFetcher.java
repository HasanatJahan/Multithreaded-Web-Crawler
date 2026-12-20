package network;

import java.io.IOException;
import java.net.URI;

/**
 * Fetches single pages. Implementations are shared by all crawl workers, so they must be
 * thread-safe.
 */
public interface PageFetcher {

    /**
     * @throws IOException if no response could be obtained, e.g. on a timeout or a refused connection
     */
    FetchResult fetch(URI url) throws IOException, InterruptedException;
}
