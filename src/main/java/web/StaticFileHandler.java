package web;

import Utility.Message;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.IOException;
import java.io.InputStream;
import java.util.Map;

/**
 * Serves the files of the web interface. Only listed files exist, so no path can escape the folder.
 */
final class StaticFileHandler implements HttpHandler {
    private static final int OK = 200;
    private static final int NOT_FOUND = 404;

    private record StaticFile(String name, String contentType) {
    }

    private static final Map<String, StaticFile> FILES_BY_PATH = Map.of(
            "/", new StaticFile("index.html", "text/html; charset=utf-8"),
            "/app.js", new StaticFile("app.js", "text/javascript; charset=utf-8"),
            "/crawl-client.js", new StaticFile("crawl-client.js", "text/javascript; charset=utf-8"),
            "/style.css", new StaticFile("style.css", "text/css; charset=utf-8"));

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        StaticFile file = FILES_BY_PATH.get(exchange.getRequestURI().getPath());
        if (file == null) {
            Exchanges.sendText(exchange, NOT_FOUND, Message.NOT_FOUND.format());
            return;
        }
        // Text from crawled pages ends up in the page, so no foreign script may ever run there.
        exchange.getResponseHeaders().set("Content-Security-Policy",
                "default-src 'self'; img-src data:; base-uri 'none'; form-action 'self'; frame-ancestors 'none'");
        exchange.getResponseHeaders().set("Cache-Control", "no-cache");
        Exchanges.send(exchange, OK, file.contentType(), read(file));
    }

    private static byte[] read(StaticFile file) throws IOException {
        try (InputStream content = StaticFileHandler.class.getResourceAsStream("/web/" + file.name())) {
            if (content == null) {
                throw new IllegalStateException("Missing resource: " + file.name());
            }
            return content.readAllBytes();
        }
    }
}
