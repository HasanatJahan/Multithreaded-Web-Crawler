package network;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import testsupport.TestSite;

import java.io.IOException;
import java.io.OutputStream;
import java.net.ConnectException;
import java.net.URI;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

@Timeout(30)
class HttpPageFetcherTest {
    private final PageFetcher fetcher = new HttpPageFetcher(Duration.ofSeconds(10));
    private TestSite site;

    @BeforeEach
    void startSite() throws IOException {
        site = new TestSite();
    }

    @AfterEach
    void stopSite() {
        site.close();
    }

    @Test
    void returnsHtmlUnchanged() throws Exception {
        String html = "<p>two  words\n\tand a café</p>";
        site.content("/page", "text/html; charset=utf-8", html);

        assertEquals(new FetchResult.Html(html), fetcher.fetch(site.url("/page")));
    }

    @Test
    void identifiesItself() throws Exception {
        AtomicReference<String> userAgent = new AtomicReference<>();
        site.handle("/page", exchange -> {
            userAgent.set(exchange.getRequestHeaders().getFirst("User-Agent"));
            exchange.sendResponseHeaders(200, -1);
            exchange.close();
        });

        fetcher.fetch(site.url("/page"));

        assertEquals("simple-java-crawler/1.0", userAgent.get());
    }

    @Test
    void reportsRedirectsWithoutFollowingThem() throws Exception {
        site.redirect("/dir/old", "new");

        assertEquals(new FetchResult.Redirect(site.url("/dir/new")), fetcher.fetch(site.url("/dir/old")));
    }

    @Test
    void reportsErrorStatuses() throws Exception {
        assertEquals(new FetchResult.HttpError(404), fetcher.fetch(site.url("/missing")));
    }

    @Test
    void treatsARedirectWithoutLocationAsAnError() throws Exception {
        site.handle("/lost", exchange -> {
            exchange.sendResponseHeaders(302, -1);
            exchange.close();
        });

        assertEquals(new FetchResult.HttpError(302), fetcher.fetch(site.url("/lost")));
    }

    @Test
    void doesNotDownloadOtherContentTypes() throws Exception {
        site.handle("/endless.pdf", exchange -> {
            exchange.getResponseHeaders().set("Content-Type", "application/pdf");
            exchange.sendResponseHeaders(200, 0);
            try (OutputStream body = exchange.getResponseBody()) {
                while (true) {
                    body.write(new byte[8192]);
                }
            }
        });

        assertEquals(new FetchResult.NotHtml("application/pdf"), fetcher.fetch(site.url("/endless.pdf")));
    }

    @Test
    void stopsReadingPagesLargerThanTheLimit() throws Exception {
        site.handle("/endless.html", exchange -> {
            exchange.getResponseHeaders().set("Content-Type", "text/html");
            exchange.sendResponseHeaders(200, 0);
            try (OutputStream body = exchange.getResponseBody()) {
                while (true) {
                    body.write("<p>more</p>".repeat(1000).getBytes());
                }
            }
        });

        assertEquals(new FetchResult.TooLarge(HttpPageFetcher.MAX_PAGE_BYTES), fetcher.fetch(site.url("/endless.html")));
    }

    @Test
    void decodesTheDeclaredCharsetAndDefaultsToUtf8() throws Exception {
        site.handle("/latin1", exchange -> {
            byte[] body = "<p>café</p>".getBytes(StandardCharsets.ISO_8859_1);
            exchange.getResponseHeaders().set("Content-Type", "text/html; charset=\"ISO-8859-1\"");
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        site.content("/undeclared", "text/html", "<p>café</p>");

        assertEquals(new FetchResult.Html("<p>café</p>"), fetcher.fetch(site.url("/latin1")));
        assertEquals(new FetchResult.Html("<p>café</p>"), fetcher.fetch(site.url("/undeclared")));
    }

    @Test
    void givesUpOnABodyThatNeverEnds() {
        CountDownLatch never = new CountDownLatch(1);
        site.handle("/stalled", exchange -> {
            exchange.getResponseHeaders().set("Content-Type", "text/html");
            exchange.sendResponseHeaders(200, 0);
            exchange.getResponseBody().write("<html>".getBytes());
            exchange.getResponseBody().flush();
            awaitQuietly(never);
        });
        PageFetcher impatientFetcher = new HttpPageFetcher(Duration.ofMillis(300));

        assertThrows(HttpTimeoutException.class, () -> impatientFetcher.fetch(site.url("/stalled")));
    }

    @Test
    void reportsUnreachableServersAsIoException() {
        URI url = site.url("/");
        site.close();

        assertThrows(ConnectException.class, () -> fetcher.fetch(url));
    }

    private static void awaitQuietly(CountDownLatch latch) {
        try {
            latch.await();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt(); // The site is shutting down.
        }
    }
}
