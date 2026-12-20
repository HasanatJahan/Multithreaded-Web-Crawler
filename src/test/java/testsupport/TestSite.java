package testsupport;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** A website on a local port that records the requests it receives. Unknown paths answer 404. */
public final class TestSite implements AutoCloseable {
    private final HttpServer server;
    private final ExecutorService threadPool = Executors.newCachedThreadPool();
    private final List<String> requestedPaths = new CopyOnWriteArrayList<>();

    public TestSite() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0);
        server.setExecutor(threadPool);
        handle("/", exchange -> respond(exchange, 404, "text/html", "not found"));
        server.start();
    }

    public TestSite page(String path, String... links) {
        String html = Stream.of(links)
                .map(link -> "<a href=\"" + link + "\">link</a>")
                .collect(Collectors.joining("\n", "<html><body>", "</body></html>"));
        return content(path, "text/html; charset=utf-8", html);
    }

    public TestSite content(String path, String contentType, String body) {
        return handle(path, exchange -> respond(exchange, 200, contentType, body));
    }

    public TestSite redirect(String path, String location) {
        return handle(path, exchange -> {
            exchange.getResponseHeaders().set("Location", location);
            respond(exchange, 302, "text/html", "");
        });
    }

    public TestSite handle(String path, HttpHandler handler) {
        server.createContext(path, exchange -> {
            requestedPaths.add(exchange.getRequestURI().toString());
            handler.handle(exchange);
        });
        return this;
    }

    public URI url(String path) {
        return URI.create("http://127.0.0.1:" + server.getAddress().getPort() + path);
    }

    /** The same site under a different host name, i.e. another host from a crawler's viewpoint. */
    public URI urlOnOtherHost(String path) {
        return URI.create("http://localhost:" + server.getAddress().getPort() + path);
    }

    public List<String> requestedPaths() {
        return List.copyOf(requestedPaths);
    }

    @Override
    public void close() {
        server.stop(0);
        threadPool.shutdownNow();
    }

    private static void respond(HttpExchange exchange, int status, String contentType, String body)
            throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", contentType);
        exchange.sendResponseHeaders(status, bytes.length == 0 ? -1 : bytes.length);
        try (exchange) {
            exchange.getResponseBody().write(bytes);
        }
    }
}
