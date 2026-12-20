package audit;

import crawler.PageResult;

import java.net.URI;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * Finds content problems across the pages of a crawl.
 */
public final class ContentAudit {
    // Common rule of thumb in content audits. Real articles rarely have less.
    static final int THIN_PAGE_WORDS = 200;
    static final int DUPLICATE_SIMILARITY_PERCENT = 80;
    /**
     * Duplicate detection compares every pair of pages: about 5 s for 1,000 pages on a busy laptop
     * and over 30 s for 2,000. Larger sites need a faster method, such as MinHash.
     */
    public static final int MAX_PAGES = 1_000;

    private static final Comparator<URI> BY_URL = Comparator.comparing(URI::toString);

    private ContentAudit() {
    }

    public static AuditReport of(List<PageResult> results) {
        List<PageResult> pages = results.stream()
                .filter(result -> result.status() == PageResult.Status.CRAWLED)
                .sorted(Comparator.comparing(page -> page.target().url().toString()))
                .toList();
        return new AuditReport(
                pages.size(),
                THIN_PAGE_WORDS,
                DUPLICATE_SIMILARITY_PERCENT,
                brokenLinks(results, pages),
                thinPages(pages),
                duplicateContent(pages),
                missingTitles(pages),
                sharedTitles(pages));
    }

    private static List<AuditReport.BrokenLink> brokenLinks(List<PageResult> results, List<PageResult> pages) {
        Map<URI, String> reasonByUrl = results.stream()
                .filter(result -> result.status() == PageResult.Status.FAILED)
                .collect(Collectors.toMap(result -> result.target().url(), PageResult::detail));

        Map<URI, List<URI>> linkedFrom = new HashMap<>();
        for (PageResult page : pages) {
            page.content().siteLinks().stream()
                    .filter(reasonByUrl::containsKey)
                    .forEach(link -> linkedFrom.computeIfAbsent(link, key -> new ArrayList<>()).add(url(page)));
        }

        // Pages are sorted, so every linkedFrom list is too.
        return reasonByUrl.entrySet().stream()
                .map(broken -> new AuditReport.BrokenLink(broken.getKey(), broken.getValue(),
                        linkedFrom.getOrDefault(broken.getKey(), List.of())))
                .sorted(Comparator.comparingInt((AuditReport.BrokenLink link) -> -link.linkedFrom().size())
                        .thenComparing(AuditReport.BrokenLink::url, BY_URL))
                .toList();
    }

    private static List<AuditReport.ThinPage> thinPages(List<PageResult> pages) {
        return pages.stream()
                .filter(ContentAudit::isThin)
                .map(page -> new AuditReport.ThinPage(url(page), page.content().wordCount()))
                .sorted(Comparator.comparingInt(AuditReport.ThinPage::wordCount))
                .toList();
    }

    /**
     * Thin pages are left out: they are reported already, and pages with almost no text, such as
     * lists of links, would otherwise all count as copies of each other.
     */
    private static List<List<URI>> duplicateContent(List<PageResult> pages) {
        List<PageResult> comparable = pages.stream().filter(page -> !isThin(page)).toList();
        // Similarity is not transitive, so pages are grouped with anything they are similar to.
        int[] parent = IntStream.range(0, comparable.size()).toArray();
        for (int i = 0; i < comparable.size(); i++) {
            for (int j = i + 1; j < comparable.size(); j++) {
                if (areDuplicates(comparable.get(i), comparable.get(j))) {
                    parent[root(parent, i)] = root(parent, j);
                }
            }
        }
        return IntStream.range(0, comparable.size()).boxed()
                .collect(Collectors.groupingBy(i -> root(parent, i), TreeMap::new,
                        Collectors.mapping(i -> url(comparable.get(i)), Collectors.toList())))
                .values().stream()
                .filter(group -> group.size() > 1)
                .sorted(Comparator.comparingInt((List<URI> group) -> -group.size()))
                .toList();
    }

    private static boolean areDuplicates(PageResult page, PageResult other) {
        double similarity = page.content().fingerprint().similarity(other.content().fingerprint());
        return similarity * 100 >= DUPLICATE_SIMILARITY_PERCENT;
    }

    private static int root(int[] parent, int page) {
        int root = page;
        while (parent[root] != root) {
            // Path halving keeps the trees flat, so that a large group does not become a long chain.
            parent[root] = parent[parent[root]];
            root = parent[root];
        }
        return root;
    }

    private static List<URI> missingTitles(List<PageResult> pages) {
        return pages.stream().filter(page -> page.content().title().isBlank()).map(ContentAudit::url).toList();
    }

    private static List<AuditReport.SharedTitle> sharedTitles(List<PageResult> pages) {
        return pages.stream()
                .filter(page -> !page.content().title().isBlank())
                .collect(Collectors.groupingBy(page -> page.content().title().strip(), TreeMap::new,
                        Collectors.mapping(ContentAudit::url, Collectors.toList())))
                .entrySet().stream()
                .filter(title -> title.getValue().size() > 1)
                .map(title -> new AuditReport.SharedTitle(title.getKey(), title.getValue()))
                .sorted(Comparator.comparingInt((AuditReport.SharedTitle title) -> -title.urls().size()))
                .toList();
    }

    private static boolean isThin(PageResult page) {
        return page.content().wordCount() < THIN_PAGE_WORDS;
    }

    private static URI url(PageResult page) {
        return page.target().url();
    }
}
