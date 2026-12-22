package web;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import crawler.CrawlerManager;
import network.FetchResult;
import network.PageFetcher;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.io.InputStream;
import java.net.Socket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.charset.StandardCharsets;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Timeout(30)
class WebServerTest {
    private static final String CRAWL_EXAMPLE = """
            {"url": "https://example.com", "maxPages": 10, "maxDepth": 2}""";
    private static final String ENDLESS_CRAWL = """
            {"url": "https://example.com", "maxPages": 1000, "maxDepth": 1000}""";

    private final HttpClient client = HttpClient.newHttpClient();
    private WebServer server;

    @AfterEach
    void stopServer() {
        server.close();
    }

    @ParameterizedTest
    @CsvSource({"/, text/html", "/app.js, text/javascript", "/crawl-client.js, text/javascript", "/style.css, text/css"})
    void servesTheWebInterface(String path, String contentType) throws Exception {
        startServer(url -> new FetchResult.Html(""));

        HttpResponse<String> response = get(path);

        assertEquals(200, response.statusCode());
        assertTrue(response.headers().firstValue("Content-Type").orElseThrow().startsWith(contentType));
        assertTrue(response.headers().firstValue("Content-Security-Policy").isPresent());
    }

    @Test
    void answers404ForOtherPaths() throws Exception {
        startServer(url -> new FetchResult.Html(""));

        assertEquals(404, get("/../build.gradle.kts").statusCode());
    }

    @Test
    void streamsTheCrawlAndEndsWithTheAudit() throws Exception {
        String sentence = "Tardigrades \"survive\" extreme heat, cold, pressure and radiation.";
        startServer(url -> url.getPath().equals("/")
                ? new FetchResult.Html("<title>Home</title><p>" + sentence + "</p><a href='/missing'>x</a>")
                : new FetchResult.HttpError(404));

        HttpResponse<String> response = postCrawl(CRAWL_EXAMPLE);

        assertEquals(200, response.statusCode());
        List<JsonObject> messages = response.body().lines()
                .map(line -> JsonParser.parseString(line).getAsJsonObject()).toList();
        assertEquals(4, messages.size());
        assertFalse(messages.get(0).get("crawlId").getAsString().isEmpty());

        JsonObject home = messages.get(1);
        assertEquals("https://example.com/", home.get("url").getAsString());
        assertEquals("CRAWLED", home.get("status").getAsString());
        assertEquals("Home", home.get("title").getAsString());
        assertEquals(8, home.get("wordCount").getAsInt());
        assertEquals(sentence, home.getAsJsonArray("keySentences").get(0).getAsString());
        assertEquals("FAILED", messages.get(2).get("status").getAsString());

        JsonObject brokenLink = messages.get(3).getAsJsonObject("report").getAsJsonArray("brokenLinks")
                .get(0).getAsJsonObject();
        assertEquals("https://example.com/missing", brokenLink.get("url").getAsString());
        assertEquals("https://example.com/", brokenLink.getAsJsonArray("linkedFrom").get(0).getAsString());
    }

    @Test
    void auditsThePagesCrawledSoFarWhenStopped() throws Exception {
        startServer(endlessSite(new CountDownLatch(1)));

        try (Stream<String> lines = client.send(crawlRequest(ENDLESS_CRAWL), BodyHandlers.ofLines()).body()) {
            Iterator<JsonObject> messages = lines.map(line -> JsonParser.parseString(line).getAsJsonObject())
                    .iterator();
            String crawlId = messages.next().get("crawlId").getAsString();
            messages.next();

            assertEquals(204, postStop("{\"crawlId\": \"" + crawlId + "\"}").statusCode());

            JsonObject last = messages.next();
            while (!last.has("report")) {
                last = messages.next();
            }
            assertTrue(last.getAsJsonObject("report").get("pagesCrawled").getAsInt() >= 1);
            assertFalse(messages.hasNext());
        }
    }

    @Test
    void cannotStopUnknownCrawls() throws Exception {
        startServer(url -> new FetchResult.Html(""));

        assertEquals(404, postStop("{\"crawlId\": \"no-such-crawl\"}").statusCode());
        assertEquals(400, postStop("[]").statusCode());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "",
            "not json",
            "{\"url\": \"https://example.com\"}",
            "{\"url\": \"https://example.com\", \"maxPages\": 1.5, \"maxDepth\": 2}",
            "{\"url\": \"https://example.com\", \"maxPages\": 0, \"maxDepth\": 2}",
            "{\"url\": \"file:///etc/passwd\", \"maxPages\": 10, \"maxDepth\": 2}",
            "{\"url\": \"https://example.com\", \"maxPages\": 1001, \"maxDepth\": 2}",
    })
    void rejectsInvalidRequests(String body) throws Exception {
        startServer(url -> new FetchResult.Html(""));

        HttpResponse<String> response = postCrawl(body);

        assertEquals(400, response.statusCode());
        assertFalse(response.body().isBlank());
    }

    @Test
    void onlyAcceptsPostForCrawls() throws Exception {
        startServer(url -> new FetchResult.Html(""));

        assertEquals(405, get("/api/crawl").statusCode());
    }

    @Test
    void rejectsRequestsFromOtherWebsites() throws Exception {
        startServer(url -> new FetchResult.Html(""));

        HttpRequest.Builder request = HttpRequest.newBuilder(server.url().resolve("/api/crawl"))
                .POST(BodyPublishers.ofString(CRAWL_EXAMPLE));

        assertEquals(403, send(request.copy().header("Origin", "https://evil.example")).statusCode());
        assertEquals(403, send(request.copy().header("Origin", "null")).statusCode());
        assertEquals(200, send(request.copy().header("Origin", "http://" + server.url().getAuthority())).statusCode());
    }

    @Test
    void rejectsForeignHostNamesThatPointToThisComputer() throws Exception {
        startServer(url -> new FetchResult.Html(""));

        // HttpClient does not allow a custom Host header.
        try (Socket socket = new Socket("127.0.0.1", server.url().getPort())) {
            socket.getOutputStream().write(
                    "GET / HTTP/1.1\r\nHost: evil.example\r\nConnection: close\r\n\r\n"
                            .getBytes(StandardCharsets.US_ASCII));
            String response = new String(socket.getInputStream().readAllBytes(), StandardCharsets.UTF_8);

            assertTrue(response.startsWith("HTTP/1.1 403"), response);
        }
    }

    @Test
    void stopsTheCrawlWhenTheClientDisconnects() throws Exception {
        CountDownLatch crawlInterrupted = new CountDownLatch(1);
        startServer(endlessSite(crawlInterrupted));

        HttpResponse<InputStream> response = client.send(crawlRequest(ENDLESS_CRAWL), BodyHandlers.ofInputStream());
        response.body().read();
        response.body().close();

        assertTrue(crawlInterrupted.await(10, TimeUnit.SECONDS), "the crawl kept running");
    }

    @Test
    void leavesOutTheLastLineWhenTheCrawlFails() throws Exception {
        startServer(url -> {
            throw new IllegalStateException("simulated bug");
        });

        List<String> lines = postCrawl(CRAWL_EXAMPLE).body().lines().toList();

        assertEquals(1, lines.size());
        assertTrue(lines.get(0).contains("crawlId"), lines.get(0));
    }

    private void startServer(PageFetcher fetcher) throws IOException {
        server = WebServer.start(0, config -> new CrawlerManager(config, fetcher));
    }

    /** Every page links to a next one. Each fetch takes a moment, so a crawl is still running when stopped. */
    private static PageFetcher endlessSite(CountDownLatch crawlInterrupted) {
        return url -> {
            try {
                Thread.sleep(20);
            } catch (InterruptedException e) {
                crawlInterrupted.countDown();
                throw e;
            }
            int page = url.getPath().equals("/") ? 0 : Integer.parseInt(url.getPath().substring(1));
            return new FetchResult.Html("<a href='/" + (page + 1) + "'>endless</a>");
        };
    }

    private HttpResponse<String> postStop(String body) throws Exception {
        return send(HttpRequest.newBuilder(server.url().resolve("/api/stop")).POST(BodyPublishers.ofString(body)));
    }

    private HttpResponse<String> get(String path) throws Exception {
        return send(HttpRequest.newBuilder(URI.create(server.url() + path.substring(1))));
    }

    private HttpResponse<String> postCrawl(String body) throws Exception {
        return client.send(crawlRequest(body), BodyHandlers.ofString());
    }

    private HttpRequest crawlRequest(String body) {
        return HttpRequest.newBuilder(server.url().resolve("/api/crawl")).POST(BodyPublishers.ofString(body)).build();
    }

    private HttpResponse<String> send(HttpRequest.Builder request) throws Exception {
        return client.send(request.build(), BodyHandlers.ofString());
    }
}
