package web;

import com.sun.net.httpserver.Filter;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;
import crawler.CrawlConfig;
import crawler.CrawlerManager;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Function;

/**
 * Serves the web interface to this computer only. It has no login and crawls any URL it is given,
 * so it must not be exposed to a network as it is.
 */
public final class WebServer implements AutoCloseable {
    private static final Filter LOCAL_REQUESTS_ONLY = new LocalRequestFilter();

    private final HttpServer server;
    // A crawl occupies a request thread and a crawl thread until it ends, so neither pool has a fixed size.
    private final ExecutorService requestThreads = Executors.newCachedThreadPool();
    private final ExecutorService crawlThreads = Executors.newCachedThreadPool();

    private WebServer(HttpServer server) {
        this.server = server;
    }

    /**
     * @param port           port to listen on, or 0 for any free port
     * @param crawlerFactory creates the crawler for each requested crawl
     */
    public static WebServer start(int port, Function<CrawlConfig, CrawlerManager> crawlerFactory)
            throws IOException {
        InetSocketAddress thisComputer = new InetSocketAddress(InetAddress.getByName("127.0.0.1"), port);
        WebServer webServer = new WebServer(HttpServer.create(thisComputer, 0));

        RunningCrawls runningCrawls = new RunningCrawls();
        webServer.handle("/", new StaticFileHandler());
        webServer.handle("/api/crawl", new CrawlHandler(crawlerFactory, webServer.crawlThreads, runningCrawls));
        webServer.handle("/api/stop", new StopHandler(runningCrawls));
        webServer.server.setExecutor(webServer.requestThreads);
        webServer.server.start();
        return webServer;
    }

    private void handle(String path, HttpHandler handler) {
        server.createContext(path, handler).getFilters().add(LOCAL_REQUESTS_ONLY);
    }

    public URI url() {
        return URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/");
    }

    @Override
    public void close() {
        server.stop(0);
        requestThreads.shutdownNow();
        crawlThreads.shutdownNow();
    }
}
