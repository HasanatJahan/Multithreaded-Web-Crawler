package crawler;

import crawler.PageResult.Status;
import network.FetchResult;
import network.HttpPageFetcher;
import network.PageFetcher;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import testsupport.TestSite;

import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Timeouts turn a crawl that fails to shut down into a test failure. */
@Timeout(30)
class CrawlerManagerTest {
    private static final int THREADS = 8;
    private static final int NO_PAGE_LIMIT = 1_000;
    private static final int NO_DEPTH_LIMIT = 1_000;

    private TestSite site;

    @BeforeEach
    void startSite() throws IOException {
        site = new TestSite();
    }

    @AfterEach
    void stopSite() {
        site.close();
    }

    @RepeatedTest(value = 20, failureThreshold = 1)
    void visitsEveryPageOfACyclicSiteOnce() throws Exception {
        site.page("/start", "/a", "/b", "/start")
                .page("/a", "/b", "/c", "/start#top")
                .page("/b", "/a", "/c")
                .page("/c", "/start");

        crawl(NO_PAGE_LIMIT, NO_DEPTH_LIMIT);

        assertEquals(List.of("/a", "/b", "/c", "/start"), site.requestedPaths().stream().sorted().toList());
    }

    @Test
    void reportsBrokenLinksAndCarriesOn() throws Exception {
        site.page("/start", "/missing", "/file", "/hangup", "/ok")
                .content("/file", "application/pdf", "%PDF")
                .handle("/hangup", exchange -> exchange.close())
                .page("/ok");

        List<PageResult> results = crawl(NO_PAGE_LIMIT, NO_DEPTH_LIMIT);

        assertEquals(Map.of(
                "/start", Status.CRAWLED,
                "/missing", Status.FAILED,
                "/file", Status.SKIPPED,
                "/hangup", Status.FAILED,
                "/ok", Status.CRAWLED), statusByPath(results));
    }

    @Test
    void skipsPagesThatAreTooLarge() throws Exception {
        PageFetcher fetcher = url -> new FetchResult.TooLarge(10 * 1024 * 1024);

        List<PageResult> results = new CrawlerManager(config(NO_PAGE_LIMIT, 0), fetcher).crawl(result -> { });

        assertEquals(Status.SKIPPED, results.get(0).status());
        assertEquals("larger than 10 MB, not read", results.get(0).detail());
    }

    @Test
    void stopsAtTheDepthLimit() throws Exception {
        site.page("/start", "/one").page("/one", "/two").page("/two", "/three").page("/three");

        crawl(NO_PAGE_LIMIT, 2);

        assertEquals(List.of("/start", "/one", "/two"), site.requestedPaths());
    }

    @Test
    void stopsAtThePageLimit() throws Exception {
        site.page("/start", "/1", "/2", "/3", "/4", "/5", "/6", "/7", "/8", "/9");

        List<PageResult> results = crawl(4, NO_DEPTH_LIMIT);

        assertEquals(4, results.size());
        assertEquals(4, site.requestedPaths().size());
    }

    @Test
    void staysOnTheStartHost() throws Exception {
        site.page("/start", site.urlOnOtherHost("/elsewhere").toString(), "/leaving")
                .redirect("/leaving", site.urlOnOtherHost("/elsewhere").toString())
                .page("/elsewhere");

        crawl(NO_PAGE_LIMIT, NO_DEPTH_LIMIT);

        assertEquals(List.of("/start", "/leaving"), site.requestedPaths());
    }

    @Test
    void adoptsTheHostTheStartUrlRedirectsTo() throws Exception {
        site.redirect("/start", site.urlOnOtherHost("/home").toString())
                .page("/home", "/about")
                .page("/about");

        crawl(NO_PAGE_LIMIT, NO_DEPTH_LIMIT);

        assertEquals(List.of("/start", "/home", "/about"), site.requestedPaths());
    }

    @Test
    void survivesRedirectLoops() throws Exception {
        site.redirect("/start", "/other").redirect("/other", "/start");

        List<PageResult> results = crawl(NO_PAGE_LIMIT, NO_DEPTH_LIMIT);

        assertEquals(Map.of("/start", Status.REDIRECTED, "/other", Status.REDIRECTED), statusByPath(results));
    }

    @Test
    void fetchesPagesConcurrently() throws Exception {
        // Each leaf page is only answered once all of them have been requested at the same time.
        CyclicBarrier allRequested = new CyclicBarrier(THREADS);
        PageFetcher fetcher = url -> {
            if (url.getPath().equals("/start")) {
                return new FetchResult.Html(linksToLeaves(THREADS));
            }
            try {
                allRequested.await(10, TimeUnit.SECONDS);
            } catch (Exception e) {
                throw new IOException("pages were not fetched concurrently", e);
            }
            return new FetchResult.Html("");
        };

        List<PageResult> results = new CrawlerManager(config(NO_PAGE_LIMIT, 1), fetcher).crawl(result -> { });

        assertEquals(Set.of(Status.CRAWLED), Set.copyOf(statusByPath(results).values()));
    }

    @Test
    void passesEveryResultToTheListener() throws Exception {
        site.page("/start", "/a", "/missing").page("/a");
        ConcurrentLinkedQueue<PageResult> heard = new ConcurrentLinkedQueue<>();

        List<PageResult> results = new CrawlerManager(config(NO_PAGE_LIMIT, NO_DEPTH_LIMIT), new HttpPageFetcher())
                .crawl(heard::add);

        assertEquals(3, heard.size());
        assertEquals(Set.copyOf(results), Set.copyOf(heard));
    }

    @RepeatedTest(value = 20, failureThreshold = 1)
    void reportsAPageBeforeThePagesFoundThroughIt() throws Exception {
        PageFetcher fetcher = url -> new FetchResult.Html(
                url.getPath().equals("/start") ? linksToLeaves(THREADS) : "");
        ConcurrentLinkedQueue<PageResult> heard = new ConcurrentLinkedQueue<>();

        new CrawlerManager(config(NO_PAGE_LIMIT, 1), fetcher).crawl(heard::add);

        assertEquals("/start", heard.element().target().url().getPath());
    }

    @Test
    void recordsWhatEachPageContains() throws Exception {
        String sentence = "Tardigrades survive extreme heat, cold, pressure and radiation.";
        String offSite = site.urlOnOtherHost("/elsewhere").toString();
        site.content("/start", "text/html", "<title>Tardigrades</title><nav><p>Menu text is not counted.</p></nav>"
                + "<p>" + sentence + "</p><a href='/start'>x</a><a href='/next'>x</a><a href='" + offSite + "'>x</a>");

        List<PageResult> results = crawl(NO_PAGE_LIMIT, 0);

        PageContent content = results.get(0).content();
        assertEquals("Tardigrades", content.title());
        assertEquals(List.of(sentence), content.keySentences());
        assertEquals(8, content.wordCount());
        assertEquals(Set.of(site.url("/start"), site.url("/next")), content.siteLinks());
        assertEquals(1.0, content.fingerprint().similarity(content.fingerprint()));
    }

    @Test
    void shutsDownAndReportsUnexpectedErrors() {
        IllegalStateException bug = new IllegalStateException("bug");
        PageFetcher brokenFetcher = url -> {
            throw bug;
        };
        CrawlerManager manager = new CrawlerManager(config(NO_PAGE_LIMIT, NO_DEPTH_LIMIT), brokenFetcher);

        IllegalStateException thrown = assertThrows(IllegalStateException.class, () -> manager.crawl(result -> { }));

        assertEquals(bug, thrown.getCause());
    }

    @Test
    @Timeout(10)
    void stopsAllWorkersAtTheFirstUnexpectedError() {
        IllegalStateException bug = new IllegalStateException("bug");
        // Each page links to the broken one and to a next page, so the crawl would never end on its own.
        PageFetcher fetcher = url -> {
            if (url.getPath().equals("/broken")) {
                throw bug;
            }
            Thread.sleep(10);
            int page = url.getPath().equals("/start") ? 0 : Integer.parseInt(url.getPath().substring(1));
            return new FetchResult.Html("<a href='/broken'>x</a><a href='/" + (page + 1) + "'>x</a>");
        };
        CrawlerManager manager = new CrawlerManager(config(Integer.MAX_VALUE, Integer.MAX_VALUE), fetcher);

        IllegalStateException thrown = assertThrows(IllegalStateException.class, () -> manager.crawl(result -> { }));

        assertEquals(bug, thrown.getCause());
    }

    @Test
    void stopsWhenInterrupted() throws Exception {
        CountDownLatch fetching = new CountDownLatch(1);
        CountDownLatch workerInterrupted = new CountDownLatch(1);
        PageFetcher stuckFetcher = url -> {
            fetching.countDown();
            try {
                new CountDownLatch(1).await();
            } catch (InterruptedException e) {
                workerInterrupted.countDown();
                throw e;
            }
            return new FetchResult.Html("");
        };
        AtomicReference<Throwable> thrown = new AtomicReference<>();
        Thread crawl = new Thread(() -> {
            try {
                new CrawlerManager(config(NO_PAGE_LIMIT, NO_DEPTH_LIMIT), stuckFetcher).crawl(result -> { });
            } catch (Throwable e) {
                thrown.set(e);
            }
        });

        crawl.start();
        fetching.await();
        crawl.interrupt();
        crawl.join();

        assertInstanceOf(InterruptedException.class, thrown.get());
        assertTrue(workerInterrupted.await(10, TimeUnit.SECONDS), "worker thread was left running");
    }

    private List<PageResult> crawl(int maxPages, int maxDepth) throws InterruptedException {
        return new CrawlerManager(config(maxPages, maxDepth), new HttpPageFetcher()).crawl(result -> { });
    }

    private CrawlConfig config(int maxPages, int maxDepth) {
        return new CrawlConfig(site.url("/start"), THREADS, maxPages, maxDepth, Duration.ZERO);
    }

    private static Map<String, Status> statusByPath(List<PageResult> results) {
        return results.stream().collect(Collectors.toMap(
                result -> result.target().url().getPath(), PageResult::status));
    }

    private static String linksToLeaves(int count) {
        StringBuilder html = new StringBuilder();
        for (int i = 0; i < count; i++) {
            html.append("<a href='/leaf").append(i).append("'>x</a>");
        }
        return html.toString();
    }
}
