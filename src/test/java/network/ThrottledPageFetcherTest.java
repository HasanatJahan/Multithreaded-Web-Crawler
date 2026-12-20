package network;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.net.URI;
import java.time.Duration;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Timeout(30)
class ThrottledPageFetcherTest {

    @Test
    void spacesOutRequestsAcrossThreads() throws Exception {
        int requests = 5;
        Duration delay = Duration.ofMillis(40);
        ConcurrentLinkedQueue<Long> startTimes = new ConcurrentLinkedQueue<>();
        PageFetcher throttled = new ThrottledPageFetcher(url -> {
            startTimes.add(System.nanoTime());
            return new FetchResult.Html("");
        }, delay);
        Callable<FetchResult> request = () -> throttled.fetch(URI.create("https://example.com/"));

        long begin = System.nanoTime();
        ExecutorService threadPool = Executors.newFixedThreadPool(requests);
        try {
            for (Future<FetchResult> result : threadPool.invokeAll(Collections.nCopies(requests, request))) {
                result.get();
            }
        } finally {
            threadPool.shutdownNow();
        }

        // The nth request may not start before n delays have passed. Later is fine on a busy machine.
        List<Long> sorted = startTimes.stream().sorted().toList();
        assertEquals(requests, sorted.size());
        for (int n = 0; n < requests; n++) {
            assertTrue(sorted.get(n) - begin >= n * delay.toNanos(), "request " + n + " started too early");
        }
    }
}
