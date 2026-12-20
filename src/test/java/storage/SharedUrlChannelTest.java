package storage;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.net.URI;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

@Timeout(30)
class SharedUrlChannelTest {
    private static final int BLOCKED_CHECK_MS = 100;

    @Test
    void handsOutTargetsInOrder() throws Exception {
        SharedUrlChannel channel = new SharedUrlChannel(10);
        channel.offer(target(1));
        channel.offer(target(2));

        assertEquals(Optional.of(target(1)), channel.take());
        assertEquals(Optional.of(target(2)), channel.take());
    }

    @Test
    void ignoresUrlsOfferedBefore() throws Exception {
        SharedUrlChannel channel = new SharedUrlChannel(10);
        channel.offer(target(1));
        channel.offer(new CrawlTarget(target(1).url(), 5));

        assertEquals(List.of(target(1)), drain(channel));
    }

    @Test
    void ignoresUrlsBeyondTheLimit() throws Exception {
        SharedUrlChannel channel = new SharedUrlChannel(2);
        channel.offer(target(1));
        channel.offer(target(2));
        channel.offer(target(3));

        assertEquals(List.of(target(1), target(2)), drain(channel));
    }

    @Test
    void isFinishedWhenNothingWasOffered() throws Exception {
        assertEquals(Optional.empty(), new SharedUrlChannel(10).take());
    }

    @Test
    void waitsForTargetsInProgressBeforeFinishing() throws Exception {
        SharedUrlChannel channel = new SharedUrlChannel(10);
        channel.offer(target(1));
        channel.take();
        ExecutorService otherWorker = Executors.newSingleThreadExecutor();
        try {
            Future<Optional<CrawlTarget>> next = otherWorker.submit(channel::take);
            assertThrows(TimeoutException.class, () -> next.get(BLOCKED_CHECK_MS, TimeUnit.MILLISECONDS));

            channel.offer(target(2));
            channel.markDone();
            assertEquals(Optional.of(target(2)), next.get());

            Future<Optional<CrawlTarget>> afterLast = otherWorker.submit(channel::take);
            assertThrows(TimeoutException.class, () -> afterLast.get(BLOCKED_CHECK_MS, TimeUnit.MILLISECONDS));

            channel.markDone();
            assertEquals(Optional.empty(), afterLast.get());
        } finally {
            otherWorker.shutdownNow();
        }
    }

    @Test
    void handsOutEachUrlOnceUnderContention() throws Exception {
        int workers = 16;
        int limit = 2_000;
        SharedUrlChannel channel = new SharedUrlChannel(limit);
        channel.offer(target(0));
        // Every target n offers 2n+1 and 2n+2, each of them twice, so workers constantly race.
        Callable<List<CrawlTarget>> worker = () -> {
            List<CrawlTarget> taken = new ArrayList<>();
            Optional<CrawlTarget> next;
            while ((next = channel.take()).isPresent()) {
                taken.add(next.get());
                int n = next.get().depth();
                for (int child : new int[]{2 * n + 1, 2 * n + 2, 2 * n + 1, 2 * n + 2}) {
                    channel.offer(target(child));
                }
                channel.markDone();
            }
            return taken;
        };

        List<CrawlTarget> taken = new ArrayList<>();
        ExecutorService threadPool = Executors.newFixedThreadPool(workers);
        try {
            for (Future<List<CrawlTarget>> result : threadPool.invokeAll(Collections.nCopies(workers, worker))) {
                taken.addAll(result.get());
            }
        } finally {
            threadPool.shutdownNow();
        }

        assertEquals(limit, taken.size());
        assertEquals(limit, new HashSet<>(taken).size());
    }

    /** Uses the number as depth too, so that tests can derive a target's number from it. */
    private static CrawlTarget target(int number) {
        return new CrawlTarget(URI.create("https://example.com/" + number), number);
    }

    private static List<CrawlTarget> drain(SharedUrlChannel channel) throws InterruptedException {
        List<CrawlTarget> taken = new ArrayList<>();
        Optional<CrawlTarget> next;
        while ((next = channel.take()).isPresent()) {
            taken.add(next.get());
            channel.markDone();
        }
        return taken;
    }
}
