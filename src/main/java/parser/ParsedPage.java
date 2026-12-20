package parser;

import java.net.URI;
import java.util.List;
import java.util.Set;

/**
 * The parts of an HTML page the crawler uses.
 *
 * @param title     page title, or an empty string if it has none
 * @param links     distinct, normalized http(s) links in document order
 * @param sentences sentences of the main text in document order
 */
public record ParsedPage(String title, Set<URI> links, List<String> sentences) {
}
