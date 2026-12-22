# Multithreaded Web Crawler

[![Build](https://github.com/HasanatJahan/Multithreaded-Web-Crawler/actions/workflows/build.yml/badge.svg)](https://github.com/HasanatJahan/Multithreaded-Web-Crawler/actions/workflows/build.yml)

A content audit for websites. It crawls a site and reports:

- **Broken links**, with every page that links to them
- **Thin pages** with fewer than 200 words of text, not counting menus and footers
- **Duplicate content**: groups of pages whose text is at least 80% the same
- **Title problems**: pages without a title, and titles used by more than one page
- **What every page says**: its key sentences, word for word and without AI, and its word count

Use it in the browser on your own computer, or on the command line to list a site's pages.
**[Try the demo](https://hasanatjahan.github.io/Multithreaded-Web-Crawler/)**, which replays an
audit of a made-up site in the browser.

Starting from one URL, a pool of worker threads follows links within the same host until it runs
out of pages or reaches a limit.

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/screenshot-dark.png">
  <img src="docs/screenshot-light.png" width="700"
       alt="The content audit of a small demo bakery site: one broken link, three thin pages, two pages with the same text and title, a page without a title, and the key sentences of the home page.">
</picture>

## Requirements

Java 17 or newer. The Gradle wrapper downloads everything else.

## Web interface

```sh
./gradlew -q run --args="serve"
```

Open <http://127.0.0.1:8080>, enter a site and press Start. Pages appear as they are crawled, and
the problems are listed when the crawl ends. Stop ends it early and audits the pages crawled so far.
Download CSV gives one row per URL with its problems and key sentences. Add `--port N` to use
another port.

The server only accepts requests from its own page on this computer. It has no login and crawls any
URL it is given, including ones on your local network, so do not expose it to the internet as it is.

## Demo

The [demo](https://hasanatjahan.github.io/Multithreaded-Web-Crawler/) runs on GitHub Pages, which
has no server. It replays an audit of `demo/site`, a made-up bakery site with one of each problem
the audit finds, published along with it. In place of `crawl-client.js`, which talks to the server,
the demo has `demo/crawl-client.js`, which replays the recording. Whenever `main` changes, the Demo
workflow records the audit again with the new code and publishes the result. To build it yourself:

```sh
./gradlew installDist
demo/build-pages.sh build/pages
python3 -m http.server -d build/pages
```

Then open <http://localhost:8000>.

## Command line

```sh
./gradlew -q run --args="https://books.toscrape.com --max-pages 20"
```

| Option          | Default | Meaning                                                           |
|-----------------|---------|-------------------------------------------------------------------|
| `--threads N`   | 4       | Concurrent workers                                                |
| `--max-pages N` | 50      | Maximum URLs to request, including redirects and failures         |
| `--max-depth N` | 2       | Maximum links to follow from the start URL (0 = start page only)  |
| `--delay-ms N`  | 200     | Minimum delay between the starts of two requests, for all threads |

The delay caps the request rate: at 200 ms the crawler sends at most 5 requests per second, however
many threads it has. Extra threads only help while responses take longer than the delay.

Each visited URL is printed as it finishes, followed by a summary:

```
CRAWLED    depth=0 https://en.wikipedia.org/wiki/Sal_Khan (866 links)
REDIRECTED depth=1 https://en.wikipedia.org/wiki/Special:Random (to https://en.wikipedia.org/wiki/Crawling_Order)
```

| Status       | Meaning                                                             |
|--------------|---------------------------------------------------------------------|
| `CRAWLED`    | HTML page, links extracted                                          |
| `REDIRECTED` | Target is queued as a URL of its own if it is on the same host      |
| `SKIPPED`    | Not HTML, body not downloaded                                       |
| `FAILED`     | HTTP error, timeout (15 s) or connection problem                    |

The audit and key sentences are only shown in the web interface. The exit code is 0 if at least one page was crawled, 1 if none was, and 2 for invalid arguments.

## How it works

```
Main -> CrawlerManager -> CrawlWorker (one per thread)
                            |-- SharedUrlChannel   next URL in, found links out
                            |-- PageFetcher        throttled HTTP requests
                            |-- PageParser         HTML to title, links and sentences
                            |-- KeySentences       most representative sentences
                            `-- CrawlScope         same host, depth limit
```

`serve` starts `WebServer` instead, which runs a `CrawlerManager` for each crawl request and streams
the progress to the browser as one JSON object per line: the crawl ID (for Stop), each visited URL,
then the `ContentAudit` report. Closing the connection stops the crawl.

| Package   | Responsibility                                                     |
|-----------|--------------------------------------------------------------------|
| `app`     | Command line parsing and output                                    |
| `crawler` | Worker pool, crawl rules and results                               |
| `audit`   | Site-wide checks over the crawled pages                            |
| `storage` | `SharedUrlChannel`, the shared queue                               |
| `network` | `PageFetcher` interface, its HTTP implementation and the throttle  |
| `parser`  | Link and text extraction with [jsoup](https://jsoup.org)           |
| `summary` | Key sentences, word counts and text fingerprints                   |
| `web`     | Local web server; the page itself is in `src/main/resources/web`   |
| `Utility` | URL normalization, a concurrent set and user-facing `Message`s    |

Text shown to users lives in `src/main/resources/messages.properties`, keyed by the constants of
`Message`. The web page's own text is in `src/main/resources/web`.

**Each URL once.** URLs are normalized first (host case, default port, fragment, dot segments,
percent-encoding), then added to a concurrent set. Adding is atomic, so when two workers find the
same link at the same time, only one of them queues it.

**Knowing when to stop.** An empty queue does not mean the crawl is over, because a busy worker may
be about to add more links. `SharedUrlChannel` therefore also counts the URLs in progress, under the
same lock as the queue. Workers wait while the queue is empty and stop once nothing is in progress
either.

**Picking key sentences.** Menus, footers and similar parts are removed first. A sentence then
scores higher the more often its words are used on the page, ignoring common words such as "the".
After each pick the words it used count for less, so the next pick covers something new. This is a
variant of the SumBasic algorithm. It copies sentences and never writes any of its own.

**Finding duplicate content.** Each page's main text is cut into overlapping runs of five words. The
share of runs two pages have in common (the Jaccard index) is their similarity. Pages are grouped
with every page they are similar to, so a group can also hold pages that are only similar through a
third one. Thin pages are left out, as pages with almost no text would all look alike.

## Tests

```sh
./gradlew test
```

The tests need no internet access once the dependencies are downloaded. Crawls run against an HTTP
server on a local port. GitHub Actions builds and tests every pull request and every push to `main`
on Java 17.

## Limitations

- **`robots.txt` is not read.** Only crawl sites you own or have permission to crawl.
- Only links within the site are checked. Links to other sites are not visited.
- The web interface audits at most 1,000 pages per crawl, because duplicate detection compares
  every pair of pages. Larger sites would need a faster method, such as MinHash.
- Key sentences are tuned for English prose. They can read choppily, and pages without full
  sentences, such as link lists, get none.
- Results are shown, not stored, and an interrupted crawl cannot be resumed.
- Links created by JavaScript are not found, because pages are not rendered.
- Pages larger than 10 MB are skipped.
- Hosts with an underscore, such as `my_site.example.com`, cannot be crawled: Java's HTTP client
  does not accept them. Internationalized domain names such as `bücher.de` work.
- With several threads, pages finish in a varying order. Which pages fit within `--max-pages` can
  therefore differ between runs, and a page may be recorded at a greater depth than its shortest path.
