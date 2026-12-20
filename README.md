# Multithreaded Web Crawler

A command line web crawler in Java. Starting from one URL, a pool of worker threads follows
links within the same host until it runs out of pages or reaches a limit.

## Requirements

Java 17 or newer. The Gradle wrapper downloads everything else.

## Usage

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

The exit code is 0 if at least one page was crawled, 1 if none was, and 2 for invalid arguments.

## How it works

```
Main -> CrawlerManager -> CrawlWorker (one per thread)
                            |-- SharedUrlChannel   next URL in, found links out
                            |-- PageFetcher        throttled HTTP requests
                            |-- LinkParser         HTML to normalized links
                            `-- CrawlScope         same host, depth limit
```

| Package   | Responsibility                                                     |
|-----------|--------------------------------------------------------------------|
| `app`     | Command line parsing and output                                    |
| `crawler` | Worker pool, crawl rules and results                               |
| `storage` | `SharedUrlChannel`, the shared queue                               |
| `network` | `PageFetcher` interface, its HTTP implementation and the throttle  |
| `parser`  | Link extraction with [jsoup](https://jsoup.org)                    |
| `Utility` | URL normalization and a concurrent set                             |

**Each URL once.** URLs are normalized first (host case, default port, fragment, dot segments,
percent-encoding), then added to a concurrent set. Adding is atomic, so when two workers find the
same link at the same time, only one of them queues it.

**Knowing when to stop.** An empty queue does not mean the crawl is over, because a busy worker may
be about to add more links. `SharedUrlChannel` therefore also counts the URLs in progress, under the
same lock as the queue. Workers wait while the queue is empty and stop once nothing is in progress
either.

## Tests

```sh
./gradlew test
```

The tests need no internet access once the dependencies are downloaded. Crawls run against an HTTP
server on a local port.

## Limitations

- **`robots.txt` is not read.** Only crawl sites you own or have permission to crawl.
- Results are printed, not stored, and an interrupted crawl cannot be resumed.
- Links created by JavaScript are not found, because pages are not rendered.
- Page size is limited only by the 15 s timeout.
- With several threads, pages finish in a varying order. Which pages fit within `--max-pages` can
  therefore differ between runs, and a page may be recorded at a greater depth than its shortest path.
