package storage;

import java.net.URI;

/**
 * A URL to crawl.
 *
 * @param url   normalized URL
 * @param depth number of links followed from the start URL to get here
 */
public record CrawlTarget(URI url, int depth) {
}
