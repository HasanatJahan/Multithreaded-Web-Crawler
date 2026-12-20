package network;

import java.net.URI;

/**
 * What a server answered. Failing to get any answer at all is an IOException instead.
 */
public sealed interface FetchResult {

    record Html(String body) implements FetchResult {
    }

    record Redirect(URI location) implements FetchResult {
    }

    record NotHtml(String contentType) implements FetchResult {
    }

    /** An HTML page larger than the fetcher reads. */
    record TooLarge(int limitBytes) implements FetchResult {
    }

    record HttpError(int statusCode) implements FetchResult {
    }
}
