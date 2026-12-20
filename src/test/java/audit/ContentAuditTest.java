package audit;

import audit.AuditReport.BrokenLink;
import audit.AuditReport.SharedTitle;
import audit.AuditReport.ThinPage;
import crawler.PageContent;
import crawler.PageResult;
import crawler.PageResult.Status;
import org.junit.jupiter.api.Test;
import storage.CrawlTarget;
import summary.TextFingerprint;
import summary.Words;

import java.net.URI;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ContentAuditTest {
    private static final int ENOUGH_WORDS = ContentAudit.THIN_PAGE_WORDS;

    @Test
    void listsBrokenLinksWithThePagesLinkingToThem() {
        AuditReport report = ContentAudit.of(List.of(
                page("/a", "A", article(1), "/missing", "/gone"),
                page("/b", "B", article(2), "/missing"),
                failed("/gone", "HTTP 410"),
                failed("/missing", "HTTP 404")));

        assertEquals(List.of(
                new BrokenLink(url("/missing"), "HTTP 404", List.of(url("/a"), url("/b"))),
                new BrokenLink(url("/gone"), "HTTP 410", List.of(url("/a")))), report.brokenLinks());
    }

    @Test
    void reportsABrokenStartUrlWithoutLinkingPages() {
        AuditReport report = ContentAudit.of(List.of(failed("/", "ConnectException")));

        assertEquals(List.of(new BrokenLink(url("/"), "ConnectException", List.of())), report.brokenLinks());
        assertEquals(0, report.pagesCrawled());
    }

    @Test
    void listsThinPagesShortestFirst() {
        AuditReport report = ContentAudit.of(List.of(
                page("/long", "Long", article(1)),
                page("/short", "Short", words(ENOUGH_WORDS - 1)),
                page("/empty", "Empty", "")));

        assertEquals(List.of(new ThinPage(url("/empty"), 0), new ThinPage(url("/short"), ENOUGH_WORDS - 1)),
                report.thinPages());
    }

    @Test
    void groupsPagesWithLargelyTheSameText() {
        String shared = article(1);
        AuditReport report = ContentAudit.of(List.of(
                page("/original", "Original", shared),
                page("/copy", "Copy", shared + " Updated in May."),
                page("/print", "Print", shared),
                page("/other", "Other", article(2)),
                page("/other-copy", "Other copy", article(2)),
                page("/unrelated", "Unrelated", article(3))));

        assertEquals(List.of(
                List.of(url("/copy"), url("/original"), url("/print")),
                List.of(url("/other"), url("/other-copy"))), report.duplicateContent());
    }

    @Test
    void doesNotCountThinPagesAsDuplicates() {
        AuditReport report = ContentAudit.of(List.of(page("/a", "A", "Same few words on both pages here."),
                page("/b", "B", "Same few words on both pages here.")));

        assertEquals(List.of(), report.duplicateContent());
    }

    @Test
    void listsMissingAndSharedTitles() {
        AuditReport report = ContentAudit.of(List.of(
                page("/a", "Products", article(1)),
                page("/b", " Products ", article(2)),
                page("/c", "", article(3)),
                page("/d", "About", article(4))));

        assertEquals(List.of(url("/c")), report.missingTitles());
        assertEquals(List.of(new SharedTitle("Products", List.of(url("/a"), url("/b")))), report.sharedTitles());
    }

    @Test
    void auditsOnlyPagesNotRedirectsOrOtherFiles() {
        AuditReport report = ContentAudit.of(List.of(
                result("/old", Status.REDIRECTED, "to /new", PageContent.NONE),
                result("/file.pdf", Status.SKIPPED, "application/pdf", PageContent.NONE)));

        assertEquals(new AuditReport(0, ENOUGH_WORDS, ContentAudit.DUPLICATE_SIMILARITY_PERCENT,
                List.of(), List.of(), List.of(), List.of(), List.of()), report);
    }

    private static PageResult page(String path, String title, String text, String... linkedPaths) {
        List<String> words = Words.of(text);
        Set<URI> links = Set.of(linkedPaths).stream().map(ContentAuditTest::url).collect(Collectors.toSet());
        return result(path, Status.CRAWLED, "",
                new PageContent(title, List.of(), words.size(), links, TextFingerprint.of(words)));
    }

    private static PageResult failed(String path, String reason) {
        return result(path, Status.FAILED, reason, PageContent.NONE);
    }

    private static PageResult result(String path, Status status, String detail, PageContent content) {
        return new PageResult(new CrawlTarget(url(path), 1), status, detail, content);
    }

    /** A text long enough not to be thin, different for every topic number. */
    private static String article(int topic) {
        return IntStream.range(0, ENOUGH_WORDS).mapToObj(i -> "topic" + topic + "word" + i)
                .collect(Collectors.joining(" "));
    }

    private static String words(int count) {
        return "word ".repeat(count);
    }

    private static URI url(String path) {
        return URI.create("https://example.com" + path);
    }
}
