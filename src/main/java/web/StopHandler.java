package web;

import Utility.Message;
import com.google.gson.JsonParseException;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.IOException;

/** Stops a crawl. Its request then ends with the audit of the pages crawled so far. */
final class StopHandler implements HttpHandler {
    private static final int STOPPED = 204;
    private static final int BAD_REQUEST = 400;
    private static final int NOT_FOUND = 404;
    private static final int METHOD_NOT_ALLOWED = 405;

    private record StopRequest(String crawlId) {
    }

    private final RunningCrawls runningCrawls;

    StopHandler(RunningCrawls runningCrawls) {
        this.runningCrawls = runningCrawls;
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        if (!exchange.getRequestMethod().equals("POST")) {
            exchange.getResponseHeaders().set("Allow", "POST");
            Exchanges.sendText(exchange, METHOD_NOT_ALLOWED, Message.USE_POST.format());
            return;
        }
        StopRequest request;
        try {
            request = Exchanges.readJson(exchange, StopRequest.class);
        } catch (JsonParseException | IllegalArgumentException e) {
            Exchanges.sendText(exchange, BAD_REQUEST, Message.STOP_REQUEST_EXPECTED.format());
            return;
        }
        if (request.crawlId() != null && runningCrawls.stop(request.crawlId())) {
            Exchanges.send(exchange, STOPPED, "text/plain", new byte[0]);
        } else {
            Exchanges.sendText(exchange, NOT_FOUND, Message.NO_SUCH_CRAWL.format());
        }
    }
}
