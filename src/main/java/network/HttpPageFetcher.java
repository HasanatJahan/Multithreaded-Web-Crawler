package network;

import Utility.Message;
import Utility.UrlNormalizer;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpHeaders;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.net.http.HttpResponse.BodySubscriber;
import java.net.http.HttpResponse.ResponseInfo;
import java.net.http.HttpTimeoutException;
import java.nio.ByteBuffer;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Flow;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Fetches pages over HTTP. Redirects are reported rather than followed, so that the crawler
 * can apply its own rules (same host, no duplicates) to the redirect target.
 */
public final class HttpPageFetcher implements PageFetcher {
    // Some sites, Wikipedia among them, answer 403 to Java's default User-Agent.
    private static final String USER_AGENT = "simple-java-crawler/1.0";
    private static final Duration DEFAULT_TIMEOUT = Duration.ofSeconds(15);
    private static final int OK = 200;
    private static final Set<Integer> REDIRECT_STATUSES = Set.of(301, 302, 303, 307, 308);
    private static final Set<String> HTML_MEDIA_TYPES = Set.of("text/html", "application/xhtml+xml");

    private final Duration timeout;
    private final HttpClient client;

    public HttpPageFetcher() {
        this(DEFAULT_TIMEOUT);
    }

    /** @param timeout limit for one whole exchange, from connecting to the last byte of the body */
    public HttpPageFetcher(Duration timeout) {
        this.timeout = timeout;
        this.client = HttpClient.newBuilder()
                .connectTimeout(timeout)
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    @Override
    public FetchResult fetch(URI url) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(url)
                .header("User-Agent", USER_AGENT)
                .header("Accept", String.join(", ", HTML_MEDIA_TYPES))
                .build();
        return toFetchResult(url, send(request));
    }

    private FetchResult toFetchResult(URI url, HttpResponse<String> response) {
        int status = response.statusCode();
        if (REDIRECT_STATUSES.contains(status)) {
            return response.headers().firstValue("Location")
                    .flatMap(location -> UrlNormalizer.resolve(url, location))
                    .<FetchResult>map(FetchResult.Redirect::new)
                    .orElseGet(() -> new FetchResult.HttpError(status));
        }
        if (status != OK) {
            return new FetchResult.HttpError(status);
        }
        String contentType = contentType(response.headers());
        return isHtml(contentType)
                ? new FetchResult.Html(response.body())
                : new FetchResult.NotHtml(contentType);
    }

    private HttpResponse<String> send(HttpRequest request) throws IOException, InterruptedException {
        // HttpRequest.timeout stops counting once the headers arrive, so a server that trickles
        // its body could hold a worker forever. Waiting on the future covers the whole exchange.
        CompletableFuture<HttpResponse<String>> exchange =
                client.sendAsync(request, HttpPageFetcher::readBodyIfHtml);
        try {
            return exchange.get(timeout.toMillis(), TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            throw new HttpTimeoutException(Message.DETAIL_TIMEOUT.format(timeout.toMillis()));
        } catch (ExecutionException e) {
            if (e.getCause() instanceof IOException ioException) {
                throw ioException;
            }
            throw new IllegalStateException("Unexpected failure fetching " + request.uri(), e.getCause());
        } finally {
            // Aborts the exchange after a timeout or interrupt. No effect once it has completed.
            exchange.cancel(true);
        }
    }

    private static BodySubscriber<String> readBodyIfHtml(ResponseInfo response) {
        boolean isPage = response.statusCode() == OK && isHtml(contentType(response.headers()));
        return isPage ? BodyHandlers.ofString().apply(response) : new AbortedBody();
    }

    private static String contentType(HttpHeaders headers) {
        return headers.firstValue("Content-Type").orElse("unknown content type");
    }

    private static boolean isHtml(String contentType) {
        String mediaType = contentType.split(";", 2)[0].strip().toLowerCase(Locale.ROOT);
        return HTML_MEDIA_TYPES.contains(mediaType);
    }

    /** Stops the transfer of a body nobody needs, e.g. a large PDF, instead of downloading it. */
    private static final class AbortedBody implements BodySubscriber<String> {
        @Override
        public CompletionStage<String> getBody() {
            return CompletableFuture.completedFuture("");
        }

        @Override
        public void onSubscribe(Flow.Subscription subscription) {
            subscription.cancel();
        }

        @Override
        public void onNext(List<ByteBuffer> item) {
        }

        @Override
        public void onError(Throwable throwable) {
        }

        @Override
        public void onComplete() {
        }
    }
}
