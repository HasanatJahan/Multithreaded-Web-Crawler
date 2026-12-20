package network;

import Utility.Message;
import Utility.UrlNormalizer;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpHeaders;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodySubscriber;
import java.net.http.HttpResponse.ResponseInfo;
import java.net.http.HttpTimeoutException;
import java.io.ByteArrayOutputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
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
import java.util.regex.Matcher;
import java.util.regex.Pattern;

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
    // Real pages rarely exceed 2 MB. The limit keeps a runaway response from exhausting memory.
    static final int MAX_PAGE_BYTES = 10 * 1024 * 1024;
    private static final Pattern CHARSET = Pattern.compile("(?i)charset\\s*=\\s*\"?([^\";\\s]+)");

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
        try {
            return toFetchResult(url, send(request));
        } catch (PageTooLargeException e) {
            return new FetchResult.TooLarge(MAX_PAGE_BYTES);
        }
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
        String contentType = contentType(response.headers());
        boolean isPage = response.statusCode() == OK && isHtml(contentType);
        return isPage ? new LimitedBody(charsetOf(contentType)) : new AbortedBody();
    }

    /** Like BodyHandlers.ofString: the declared charset, or UTF-8 if none or an unknown one is declared. */
    private static Charset charsetOf(String contentType) {
        Matcher charset = CHARSET.matcher(contentType);
        if (charset.find()) {
            try {
                return Charset.forName(charset.group(1));
            } catch (IllegalArgumentException e) {
                // Browsers also fall back on unknown names.
            }
        }
        return StandardCharsets.UTF_8;
    }

    private static String contentType(HttpHeaders headers) {
        return headers.firstValue("Content-Type").orElse("unknown content type");
    }

    private static boolean isHtml(String contentType) {
        String mediaType = contentType.split(";", 2)[0].strip().toLowerCase(Locale.ROOT);
        return HTML_MEDIA_TYPES.contains(mediaType);
    }

    private static final class PageTooLargeException extends IOException {
        private static final long serialVersionUID = 1L;

        PageTooLargeException() {
            super("Page larger than " + MAX_PAGE_BYTES + " bytes");
        }
    }

    /** Reads a body as text, but stops the transfer once it grows past {@link #MAX_PAGE_BYTES}. */
    private static final class LimitedBody implements BodySubscriber<String> {
        private final Charset charset;
        private final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        private final CompletableFuture<String> text = new CompletableFuture<>();
        private Flow.Subscription subscription;

        LimitedBody(Charset charset) {
            this.charset = charset;
        }

        @Override
        public CompletionStage<String> getBody() {
            return text;
        }

        @Override
        public void onSubscribe(Flow.Subscription subscription) {
            this.subscription = subscription;
            subscription.request(Long.MAX_VALUE);
        }

        @Override
        public void onNext(List<ByteBuffer> buffers) {
            if (text.isDone()) {
                return; // Buffers already on their way when the transfer was stopped.
            }
            for (ByteBuffer buffer : buffers) {
                byte[] chunk = new byte[buffer.remaining()];
                buffer.get(chunk);
                bytes.write(chunk, 0, chunk.length);
            }
            if (bytes.size() > MAX_PAGE_BYTES) {
                subscription.cancel();
                text.completeExceptionally(new PageTooLargeException());
            }
        }

        @Override
        public void onError(Throwable throwable) {
            text.completeExceptionally(throwable);
        }

        @Override
        public void onComplete() {
            text.complete(bytes.toString(charset));
        }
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
