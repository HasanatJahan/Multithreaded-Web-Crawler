package web;

import Utility.Message;
import com.google.gson.Gson;
import com.sun.net.httpserver.HttpExchange;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/** Reading and answering requests in the formats this server uses. */
final class Exchanges {
    static final Gson GSON = new Gson();
    private static final int MAX_REQUEST_BYTES = 10_000;

    private Exchanges() {
    }

    /**
     * @throws com.google.gson.JsonParseException if the body is not valid JSON for the type
     * @throws IllegalArgumentException           if the body is empty
     */
    static <T> T readJson(HttpExchange exchange, Class<T> type) throws IOException {
        byte[] body = exchange.getRequestBody().readNBytes(MAX_REQUEST_BYTES);
        T value = GSON.fromJson(new String(body, StandardCharsets.UTF_8), type);
        if (value == null) {
            throw new IllegalArgumentException(Message.EMPTY_REQUEST.format());
        }
        return value;
    }

    static void sendText(HttpExchange exchange, int status, String text) throws IOException {
        send(exchange, status, "text/plain; charset=utf-8", text.getBytes(StandardCharsets.UTF_8));
    }

    static void send(HttpExchange exchange, int status, String contentType, byte[] body) throws IOException {
        exchange.getResponseHeaders().set("Content-Type", contentType);
        exchange.getResponseHeaders().set("X-Content-Type-Options", "nosniff");
        exchange.sendResponseHeaders(status, body.length == 0 ? -1 : body.length);
        exchange.getResponseBody().write(body);
        exchange.close();
    }
}
