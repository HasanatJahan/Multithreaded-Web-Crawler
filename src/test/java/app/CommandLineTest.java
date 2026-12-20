package app;

import crawler.CrawlConfig;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.net.URI;
import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CommandLineTest {

    @Test
    void usesDefaultsForOmittedOptions() {
        assertEquals(new CrawlConfig(URI.create("https://example.com/"), 4, 50, 2, Duration.ofMillis(200)),
                parse("https://example.com"));
    }

    @Test
    void readsAllOptions() {
        assertEquals(new CrawlConfig(URI.create("https://example.com/"), 8, 100, 0, Duration.ZERO),
                parse("https://example.com --max-depth 0 --threads 8 --delay-ms 0 --max-pages 100"));
    }

    @ParameterizedTest
    @CsvSource({
            "'',                                  Missing start URL",
            "example.com,                         Not a valid http(s) URL",
            "https://example.com --color 1,       Unknown option: --color",
            "https://example.com --threads,       Missing value for --threads",
            "https://example.com --threads many,  Not a whole number for --threads",
            "https://example.com --threads 0,     threads must be at least 1",
            "https://example.com --max-pages 0,   max pages must be at least 1",
            "https://example.com --max-depth -1,  max depth must be at least 0",
            "https://example.com --delay-ms -1,   request delay must not be negative",
    })
    void explainsInvalidArguments(String arguments, String expectedMessage) {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> parse(arguments));

        assertTrue(e.getMessage().startsWith(expectedMessage), e.getMessage());
    }

    private static CrawlConfig parse(String arguments) {
        return CommandLine.parse(arguments.isEmpty() ? new String[0] : arguments.split(" "));
    }
}
