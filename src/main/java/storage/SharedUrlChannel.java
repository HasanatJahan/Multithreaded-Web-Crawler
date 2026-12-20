package storage;

import Utility.ConcurrentHashSet;

import java.net.URI;
import java.util.ArrayDeque;
import java.util.Optional;
import java.util.Queue;

/**
 * The queue of URLs shared by all crawl workers. It hands out every URL at most once, caps how
 * many URLs a crawl may take on, and detects when the crawl is finished.
 *
 * <p>An empty queue alone does not mean the crawl is over, because a worker that is still busy
 * with a page may be about to offer more links. The crawl is over only when the queue is empty
 * and no target is in progress. Both are guarded by one lock so they are always seen together.
 */
public final class SharedUrlChannel {
    private final int maxUrls;

    // Thread-safe on its own, so repeated links (the vast majority) are rejected without locking.
    private final ConcurrentHashSet<URI> seenUrls = new ConcurrentHashSet<>();

    // Guarded by "this".
    private final Queue<CrawlTarget> pending = new ArrayDeque<>();
    private int acceptedCount;
    private int inProgressCount;

    public SharedUrlChannel(int maxUrls) {
        this.maxUrls = maxUrls;
    }

    /** Queues the target unless its URL was offered before or the URL limit is reached. */
    public void offer(CrawlTarget target) {
        if (!seenUrls.add(target.url())) {
            return;
        }
        synchronized (this) {
            if (acceptedCount == maxUrls) {
                return;
            }
            acceptedCount++;
            pending.add(target);
            notify();
        }
    }

    /**
     * Waits for the next target. The caller must call {@link #markDone()} once it has offered
     * every link found on that target, even if processing it failed.
     *
     * @return the next target, or empty when the crawl is finished
     */
    public synchronized Optional<CrawlTarget> take() throws InterruptedException {
        while (pending.isEmpty() && inProgressCount > 0) {
            wait();
        }
        if (pending.isEmpty()) {
            return Optional.empty();
        }
        inProgressCount++;
        return Optional.of(pending.remove());
    }

    /** Reports that a target returned by {@link #take()} has been fully processed. */
    public synchronized void markDone() {
        inProgressCount--;
        if (inProgressCount == 0 && pending.isEmpty()) {
            notifyAll();
        }
    }
}
