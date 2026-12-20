package web;

import com.sun.net.httpserver.Filter;
import com.sun.net.httpserver.HttpExchange;

import java.io.IOException;
import java.util.Set;

/**
 * Rejects requests made by other websites. Listening on the loopback address keeps other computers
 * out, but any page open in the user's browser can still send requests to it.
 */
final class LocalRequestFilter extends Filter {
    private static final Set<String> LOCAL_HOSTS = Set.of("127.0.0.1", "localhost");
    private static final int FORBIDDEN = 403;

    @Override
    public void doFilter(HttpExchange exchange, Chain chain) throws IOException {
        String host = exchange.getRequestHeaders().getFirst("Host");
        String origin = exchange.getRequestHeaders().getFirst("Origin");
        if (isLocal(host) && isSameOrigin(origin, host)) {
            chain.doFilter(exchange);
        } else {
            Exchanges.sendText(exchange, FORBIDDEN, "Only requests from this computer's own page are allowed.");
        }
    }

    /** Stops DNS rebinding, where a foreign domain is made to point at 127.0.0.1. */
    private static boolean isLocal(String host) {
        return host != null && LOCAL_HOSTS.contains(host.replaceFirst(":\\d+$", ""));
    }

    /** Browsers send the origin with every POST. Page loads and tools such as curl leave it out. */
    private static boolean isSameOrigin(String origin, String host) {
        return origin == null || origin.equals("http://" + host);
    }

    @Override
    public String description() {
        return "Rejects requests made by other websites";
    }
}
