package web;

import Utility.UrlNormalizer;
import crawler.CrawlConfig;

/**
 * Body of a crawl request. Fields are null if the client left them out.
 */
record CrawlRequest(String url, Integer maxPages, Integer maxDepth) {

    /** @throws IllegalArgumentException with a message for the user if a value is missing or invalid */
    CrawlConfig toConfig() {
        if (url == null || maxPages == null || maxDepth == null) {
            throw new IllegalArgumentException("url, maxPages and maxDepth are required");
        }
        return new CrawlConfig(
                UrlNormalizer.normalize(url)
                        .orElseThrow(() -> new IllegalArgumentException("Not a valid http(s) URL: " + url)),
                CrawlConfig.DEFAULT_THREADS, maxPages, maxDepth, CrawlConfig.DEFAULT_REQUEST_DELAY);
    }
}
