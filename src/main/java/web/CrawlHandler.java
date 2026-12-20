package web;

import Utility.Message;
import audit.ContentAudit;
import com.google.gson.JsonParseException;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import crawler.CrawlConfig;
import crawler.CrawlerManager;
import crawler.PageResult;

import java.io.IOException;
import java.io.OutputStream;
import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.concurrent.FutureTask;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.function.Function;

/**
 * Runs a crawl for each POST request and streams its progress, one JSON object per line: the crawl
 * ID, then each visited page, then the audit. Closing the connection stops the crawl.
 *
 * <p>The crawl runs on a thread of its own and only this request thread writes the response. Stopping
 * a crawl interrupts its thread, and an interrupt during a write would close the connection before
 * the audit is sent.
 */
final class CrawlHandler implements HttpHandler {
    private static final Logger LOGGER = System.getLogger(CrawlHandler.class.getName());
    private static final int OK = 200;
    private static final int BAD_REQUEST = 400;
    private static final int METHOD_NOT_ALLOWED = 405;
    private static final int STREAMED = 0;
    private static final Optional<PageResult> END_OF_CRAWL = Optional.empty();

    private final Function<CrawlConfig, CrawlerManager> crawlerFactory;
    private final Executor crawlThreads;
    private final RunningCrawls runningCrawls;

    CrawlHandler(Function<CrawlConfig, CrawlerManager> crawlerFactory, Executor crawlThreads,
                 RunningCrawls runningCrawls) {
        this.crawlerFactory = crawlerFactory;
        this.crawlThreads = crawlThreads;
        this.runningCrawls = runningCrawls;
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        if (!exchange.getRequestMethod().equals("POST")) {
            exchange.getResponseHeaders().set("Allow", "POST");
            Exchanges.sendText(exchange, METHOD_NOT_ALLOWED, Message.USE_POST.format());
            return;
        }
        CrawlConfig config;
        try {
            config = Exchanges.readJson(exchange, CrawlRequest.class).toConfig();
        } catch (JsonParseException e) {
            Exchanges.sendText(exchange, BAD_REQUEST, Message.INVALID_JSON.format());
            return;
        } catch (IllegalArgumentException e) {
            Exchanges.sendText(exchange, BAD_REQUEST, e.getMessage());
            return;
        }

        exchange.getResponseHeaders().set("Content-Type", "application/x-ndjson");
        exchange.sendResponseHeaders(OK, STREAMED);
        try (exchange) {
            crawlAndStream(config, exchange.getResponseBody());
        } catch (IOException e) {
            LOGGER.log(Level.DEBUG, "Client of the crawl of {0} went away", config.startUrl());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt(); // The server is shutting down.
        } catch (RuntimeException e) {
            // The server would drop it silently. The client notices the missing audit.
            LOGGER.log(Level.ERROR, "Crawl of " + config.startUrl() + " failed", e);
        }
    }

    private void crawlAndStream(CrawlConfig config, OutputStream response)
            throws IOException, InterruptedException {
        BlockingQueue<Optional<PageResult>> visitedPages = new LinkedBlockingQueue<>();
        FutureTask<List<PageResult>> crawl = new FutureTask<>(
                () -> crawlerFactory.apply(config).crawl(result -> visitedPages.add(Optional.of(result)))) {
            @Override
            protected void done() {
                // Also runs when the crawl is stopped before its thread even started.
                visitedPages.add(END_OF_CRAWL);
            }
        };
        String crawlId = runningCrawls.add(crawl);
        try {
            crawlThreads.execute(crawl);
            send(response, new CrawlMessage.Started(crawlId));
            List<PageResult> results = new ArrayList<>();
            for (Optional<PageResult> next = visitedPages.take(); next.isPresent(); next = visitedPages.take()) {
                results.add(next.get());
                send(response, CrawlMessage.PageVisited.of(next.get()));
            }
            rethrowFailure(crawl);
            send(response, new CrawlMessage.Finished(ContentAudit.of(results)));
        } finally {
            runningCrawls.remove(crawlId);
            crawl.cancel(true); // No effect if it ended. Stops it if the client went away.
        }
    }

    private static void rethrowFailure(FutureTask<List<PageResult>> crawl) throws InterruptedException {
        try {
            crawl.get();
        } catch (CancellationException e) {
            // Stopped by the user: the audit covers the pages visited so far.
        } catch (ExecutionException e) {
            throw new IllegalStateException("Crawl failed", e.getCause());
        }
    }

    private static void send(OutputStream response, CrawlMessage message) throws IOException {
        response.write((Exchanges.GSON.toJson(message) + "\n").getBytes(StandardCharsets.UTF_8));
        response.flush();
    }
}
