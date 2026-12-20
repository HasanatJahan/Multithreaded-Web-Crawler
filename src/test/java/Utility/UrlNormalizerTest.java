package Utility;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.net.URI;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

class UrlNormalizerTest {

    @ParameterizedTest
    @CsvSource({
            "HTTPS://Example.COM/Path,           https://example.com/Path",
            "https://example.com,                https://example.com/",
            "https://example.com?q=1,            https://example.com/?q=1",
            "http://example.com:80/,             http://example.com/",
            "https://example.com:443/,           https://example.com/",
            "https://example.com:8443/,          https://example.com:8443/",
            "https://example.com/a#section,      https://example.com/a",
            "https://example.com/a/./b/../c,     https://example.com/a/c",
            "https://user:secret@example.com/,   https://example.com/",
            "https://example.com/café,           https://example.com/caf%C3%A9",
            "https://example.com/caf%C3%A9,      https://example.com/caf%C3%A9",
            "https://example.com/a b|c,          https://example.com/a%20b%7Cc",
            "https://example.com/a?x=1&y=%26,    https://example.com/a?x=1&y=%26",
            "https://example.com/50%-off,        https://example.com/50%25-off",
            "https://example.com/sale?off=100%,  https://example.com/sale?off=100%25",
            "https://example.com/%zz,            https://example.com/%25zz",
            "https://Bücher.de/straße,           https://xn--bcher-kva.de/stra%C3%9Fe",
            "https://user@bücher.de:8443/,       https://xn--bcher-kva.de:8443/",
    })
    void reducesEquivalentUrlsToOneForm(String url, String expected) {
        assertEquals(Optional.of(URI.create(expected)), UrlNormalizer.normalize(url));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "", "example.com", "/relative", "mailto:someone@example.com", "javascript:void(0)",
            "ftp://example.com/file", "http://", "https://example.com:99999/",
    })
    void rejectsWhatCannotBeCrawled(String url) {
        assertEquals(Optional.empty(), UrlNormalizer.normalize(url));
    }

    @ParameterizedTest
    @CsvSource({
            "/root,                   https://example.com/root",
            "sibling,                 https://example.com/dir/sibling",
            "?page=2,                 https://example.com/dir/page?page=2",
            "//other.example/x,       https://other.example/x",
            "https://other.example/x, https://other.example/x",
    })
    void resolvesReferencesAgainstTheBaseUrl(String reference, String expected) {
        URI base = URI.create("https://example.com/dir/page?page=1");

        assertEquals(Optional.of(URI.create(expected)), UrlNormalizer.resolve(base, reference));
    }

    @Test
    void rejectsUnresolvableReferences() {
        assertEquals(Optional.empty(),
                UrlNormalizer.resolve(URI.create("https://example.com/"), "http://[broken"));
    }
}
