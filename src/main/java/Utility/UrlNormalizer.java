package Utility;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Reduces equivalent URLs to one canonical form, so the same page is never crawled twice
 * under two spellings. Anything that is not a crawlable http(s) URL yields an empty result.
 */
public final class UrlNormalizer {
    // Browsers accept these unescaped in links, but java.net.URI rejects them.
    private static final Pattern UNESCAPED_CHARACTER = Pattern.compile("[ \"<>\\\\^`{|}]");
    private static final int MAX_PORT = 65_535;

    private UrlNormalizer() {
    }

    public static Optional<URI> normalize(String url) {
        return parse(url).flatMap(UrlNormalizer::canonicalize);
    }

    /** Resolves a possibly relative reference, such as a Location header, against a base URL. */
    public static Optional<URI> resolve(URI base, String reference) {
        // URI.resolve drops the last path segment for query-only references, contrary to RFC 3986.
        String target = reference.startsWith("?") ? base.getRawPath() + reference : reference;
        return parse(target).map(base::resolve).flatMap(UrlNormalizer::canonicalize);
    }

    private static Optional<URI> parse(String url) {
        String escaped = UNESCAPED_CHARACTER.matcher(url.strip())
                .replaceAll(match -> String.format("%%%02X", (int) match.group().charAt(0)));
        try {
            return Optional.of(new URI(escaped));
        } catch (URISyntaxException e) {
            // Broken links are normal on the web, so they are a result here and not an error.
            return Optional.empty();
        }
    }

    private static Optional<URI> canonicalize(URI url) {
        if (url.getScheme() == null || url.getHost() == null || url.getPort() > MAX_PORT) {
            return Optional.empty();
        }
        String scheme = url.getScheme().toLowerCase(Locale.ROOT);
        if (!scheme.equals("http") && !scheme.equals("https")) {
            return Optional.empty();
        }

        URI withoutDotSegments = url.normalize();
        String path = withoutDotSegments.getRawPath();
        String query = withoutDotSegments.getRawQuery();

        // Fragments never reach the server, and user info could leak credentials, so both are dropped.
        String canonical = scheme + "://" + url.getHost().toLowerCase(Locale.ROOT)
                + (isDefaultPort(scheme, url.getPort()) ? "" : ":" + url.getPort())
                + (path.isEmpty() ? "/" : path)
                + (query == null ? "" : "?" + query);

        // toASCIIString makes "/café" and "/caf%C3%A9" compare equal.
        return Optional.of(URI.create(URI.create(canonical).toASCIIString()));
    }

    private static boolean isDefaultPort(String scheme, int port) {
        return port == -1
                || (scheme.equals("http") && port == 80)
                || (scheme.equals("https") && port == 443);
    }
}
