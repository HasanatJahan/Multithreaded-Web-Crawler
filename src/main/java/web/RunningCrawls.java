package web;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Future;

/** Crawls in progress, by an ID that is hard to guess, so that a client can stop its own crawl. */
final class RunningCrawls {
    private final Map<String, Future<?>> crawlsById = new ConcurrentHashMap<>();

    String add(Future<?> crawl) {
        String crawlId = UUID.randomUUID().toString();
        crawlsById.put(crawlId, crawl);
        return crawlId;
    }

    void remove(String crawlId) {
        crawlsById.remove(crawlId);
    }

    /** @return false if no such crawl is running */
    boolean stop(String crawlId) {
        Future<?> crawl = crawlsById.get(crawlId);
        if (crawl == null) {
            return false;
        }
        crawl.cancel(true);
        return true;
    }
}
