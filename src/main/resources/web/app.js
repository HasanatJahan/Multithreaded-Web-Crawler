const form = document.querySelector("#crawl-form");
const startButton = document.querySelector("#start");
const stopButton = document.querySelector("#stop");
const downloadButton = document.querySelector("#download");
const progress = document.querySelector("#progress");
const reportView = document.querySelector("#report");
const pagesView = document.querySelector("#pages");
const pageList = document.querySelector("#page-list");
const pageTemplate = document.querySelector("#page-template");
const others = document.querySelector("#others");

const STATUS_LABELS = { CRAWLED: "Page", REDIRECTED: "Redirect", SKIPPED: "Not a web page", FAILED: "Failed" };
const numberFormat = new Intl.NumberFormat();

/** The current crawl: every visited URL and, once it has ended, the audit. */
let audit = { pages: new Map(), report: null, siteName: "" };
let isCrawling = false;

// ---- Running a crawl ----

form.addEventListener("submit", async (event) => {
  event.preventDefault();
  if (isCrawling) {
    return; // Enter in a field submits the form even while Start is hidden.
  }
  let request;
  try {
    request = readForm();
  } catch (error) {
    progress.textContent = error.message;
    return;
  }
  const connection = new AbortController();
  let crawlId = null;
  let isStopping = false;
  stopButton.onclick = async () => {
    isStopping = true;
    stopButton.disabled = true;
    progress.textContent = "Stopping…";
    const stopped = crawlId && (await requestStop(crawlId));
    if (!stopped) {
      connection.abort();
    }
  };

  audit = { pages: new Map(), report: null, siteName: new URL(request.url).hostname };
  clearResults();
  setRunning(true);
  progress.textContent = "Starting…";
  try {
    for await (const message of crawl(request, connection.signal)) {
      if (message.crawlId) {
        crawlId = message.crawlId;
      } else if (message.url) {
        audit.pages.set(message.url, message);
        showPage(message);
        if (!isStopping) {
          progress.textContent = `Visited ${countOf(audit.pages.size, "URL")} of at most ${request.maxPages}. ` +
            "Problems are listed when the crawl ends.";
        }
      } else if (message.report) {
        audit.report = message.report;
      }
    }
    if (!audit.report) {
      throw new Error("the crawl ended early. The terminal running the server shows why.");
    }
    showReport(audit.report);
    progress.textContent = audit.report.pagesCrawled === 0
      ? "No page could be audited. The reasons are listed below."
      : `${isStopping ? "Stopped" : "Done"}. Audited ${countOf(audit.report.pagesCrawled, "page")}.`;
  } catch (error) {
    progress.textContent = connection.signal.aborted
      ? `Stopped after ${countOf(audit.pages.size, "URL")}.`
      : `Something went wrong: ${error.message}`;
  } finally {
    // Without any page, the reasons are the result, e.g. that the start page timed out.
    others.open = pageList.children.length === 0;
    setRunning(false);
  }
});

/** @throws {Error} with a message for the user if the site is not a web address */
function readForm() {
  const fields = new FormData(form);
  const input = fields.get("url").trim();
  let url;
  try {
    url = new URL(/^[a-z]+:\/\//i.test(input) ? input : `https://${input}`);
  } catch {
    throw new Error(`“${input}” is not a web address.`);
  }
  return {
    url: url.href,
    maxPages: Number(fields.get("maxPages")),
    maxDepth: Number(fields.get("maxDepth")),
  };
}

/** Yields the server's messages as they arrive: the crawl ID, each visited URL, then the report. */
async function* crawl(request, signal) {
  const response = await fetch("api/crawl", { method: "POST", body: JSON.stringify(request), signal });
  if (!response.ok) {
    throw new Error(await response.text());
  }
  yield* readJsonLines(response.body);
}

async function requestStop(crawlId) {
  try {
    return (await fetch("api/stop", { method: "POST", body: JSON.stringify({ crawlId }) })).ok;
  } catch {
    return false;
  }
}

async function* readJsonLines(stream) {
  const reader = stream.pipeThrough(new TextDecoderStream()).getReader();
  let incompleteLine = "";
  for (;;) {
    const { value, done } = await reader.read();
    if (done) {
      return;
    }
    const lines = (incompleteLine + value).split("\n");
    incompleteLine = lines.pop();
    for (const line of lines) {
      yield JSON.parse(line);
    }
  }
}

// ---- Showing results ----
// Titles, sentences and URLs come from foreign websites, so they are only ever inserted as text.

function showPage(page) {
  pagesView.hidden = false;
  if (page.status === "CRAWLED") {
    pageList.append(createPageSummary(page));
  } else {
    showOther(page);
  }
}

function createPageSummary(page) {
  const summary = pageTemplate.content.cloneNode(true);
  summary.querySelector("h3").replaceChildren(createPageLink(page.url));
  summary.querySelector(".meta").textContent = `${countOf(page.wordCount, "word")} · ${page.url}`;
  const sentences = page.keySentences.map((sentence) => createElement("li", sentence));
  if (sentences.length === 0) {
    sentences.push(createElement("li", "No full sentences found on this page.", "empty"));
  }
  summary.querySelector(".sentences").append(...sentences);
  return summary;
}

function showOther(page) {
  const item = createElement("li", page.url);
  item.append(createElement("span", ` ${STATUS_LABELS[page.status]}: ${page.detail}`, "reason"));
  const list = others.querySelector("ul");
  list.append(item);
  others.querySelector("summary").textContent = `${countOf(list.children.length, "URL")} that are not pages`;
  others.hidden = false;
}

function showReport(report) {
  const duplicatePages = report.duplicateContent.flat().length;
  const titlePages = report.missingTitles.length + report.sharedTitles.flatMap((shared) => shared.urls).length;
  document.querySelector("#totals").replaceChildren(
    createTotal(report.pagesCrawled, ["page audited", "pages audited"], "#pages", false),
    createTotal(report.brokenLinks.length, ["broken link", "broken links"], "#broken-links", true),
    createTotal(report.thinPages.length, ["thin page", "thin pages"], "#thin-pages", true),
    createTotal(duplicatePages, ["page with duplicate content", "pages with duplicate content"],
      "#duplicate-content", true),
    createTotal(titlePages, ["page with title problems", "pages with title problems"], "#title-problems", true),
  );

  showFindings("#broken-links", report.brokenLinks.map(createBrokenLinkFinding));

  document.querySelector("#thin-pages .explanation").textContent =
    `Pages with fewer than ${report.thinPageWords} words of text, not counting menus and footers. ` +
    "Fine for contact or list pages; on articles and product pages it usually means missing content.";
  showFindings("#thin-pages", report.thinPages.map((thin) =>
    createFinding(createPageLink(thin.url), ` ${countOf(thin.wordCount, "word")}`)));

  document.querySelector("#duplicate-content .explanation").textContent =
    `Pages whose text is at least ${report.duplicateSimilarityPercent}% the same. Merge them, or make ` +
    "each one distinct.";
  showFindings("#duplicate-content", report.duplicateContent.map((group) =>
    createFinding(createElement("span", `${group.length} pages`), createPageList(group))));

  showFindings("#title-problems", [
    ...report.missingTitles.map((url) => createFinding(createPageLink(url), " has no title")),
    ...report.sharedTitles.map((shared) => createFinding(
      createElement("span", `“${shared.title}” is the title of ${shared.urls.length} pages`),
      createPageList(shared.urls))),
  ]);

  reportView.hidden = false;
  downloadButton.hidden = false;
}

/** @param labels the singular and the plural */
function createTotal(count, [singular, plural], target, isProblem) {
  const value = createElement("span", numberFormat.format(count), "total-value");
  if (isProblem) {
    const isClear = count === 0;
    value.prepend(createElement("span", isClear ? "✓" : "!", `status-icon ${isClear ? "good" : "warning"}`));
    value.firstChild.setAttribute("aria-hidden", "true");
  }
  const link = createElement("a");
  link.href = target;
  link.append(value, createElement("span", count === 1 ? singular : plural, "total-label"));
  const tile = createElement("li");
  tile.append(link);
  return tile;
}

function createBrokenLinkFinding(broken) {
  const description = createElement("span", ` ${broken.reason}`, "reason");
  if (broken.linkedFrom.length === 0) {
    return createFinding(createElement("span", broken.url), description,
      createElement("div", "Not linked from any audited page: it is the start URL or was reached through a redirect.",
        "reason"));
  }
  const sources = createElement("details");
  sources.append(createElement("summary", `Linked from ${countOf(broken.linkedFrom.length, "page")}`),
    createPageList(broken.linkedFrom));
  return createFinding(createElement("span", broken.url), description, sources);
}

function showFindings(sectionSelector, findings) {
  const list = document.querySelector(`${sectionSelector} .findings`);
  list.replaceChildren(...findings);
  if (findings.length === 0) {
    list.append(createElement("li", "None found.", "none-found"));
  }
}

function createFinding(...parts) {
  const item = createElement("li");
  item.append(...parts);
  return item;
}

/** Lists pages by title, with their path, because pages in one list often share a title. */
function createPageList(urls) {
  const list = createElement("ul");
  list.append(...urls.map((url) => createFinding(createPageLink(url), createElement("span", ` ${pathOf(url)}`, "path"))));
  return list;
}

function pathOf(url) {
  const { pathname, search } = new URL(url);
  return pathname + search;
}

/** Links to the page, named by its title where the crawl found one. */
function createPageLink(url) {
  const link = createElement("a", audit.pages.get(url)?.title || url);
  link.href = url;
  link.target = "_blank";
  link.rel = "noreferrer";
  return link;
}

function createElement(tag, text, className) {
  const element = document.createElement(tag);
  if (text !== undefined) {
    element.textContent = text;
  }
  if (className) {
    element.className = className;
  }
  return element;
}

function countOf(count, noun) {
  return `${numberFormat.format(count)} ${noun}${count === 1 ? "" : "s"}`;
}

function clearResults() {
  reportView.hidden = true;
  pagesView.hidden = true;
  downloadButton.hidden = true;
  pageList.replaceChildren();
  others.querySelector("ul").replaceChildren();
  others.hidden = true;
  others.open = false;
}

function setRunning(isRunning) {
  isCrawling = isRunning;
  startButton.hidden = isRunning;
  stopButton.hidden = !isRunning;
  stopButton.disabled = false;
}

// ---- CSV export ----

downloadButton.addEventListener("click", () => {
  const csv = toCsv(createAuditRows(audit));
  const link = createElement("a");
  // The byte order mark makes Excel read the file as UTF-8.
  link.href = URL.createObjectURL(new Blob(["\ufeff", csv], { type: "text/csv;charset=utf-8" }));
  link.download = `content-audit-${audit.siteName}.csv`;
  link.click();
  URL.revokeObjectURL(link.href);
});

/** One row per visited URL, with its problems spelled out. */
function createAuditRows({ pages, report }) {
  const problems = new Map();
  const addProblem = (url, problem) => problems.set(url, [...(problems.get(url) ?? []), problem]);
  for (const broken of report.brokenLinks) {
    addProblem(broken.url, `Broken (${broken.reason}), linked from ${countOf(broken.linkedFrom.length, "page")}`);
  }
  for (const thin of report.thinPages) {
    addProblem(thin.url, `Thin (${countOf(thin.wordCount, "word")})`);
  }
  for (const group of report.duplicateContent) {
    group.forEach((url) => addProblem(url, `Duplicate content (${countOf(group.length - 1, "similar page")})`));
  }
  report.missingTitles.forEach((url) => addProblem(url, "Missing title"));
  for (const shared of report.sharedTitles) {
    shared.urls.forEach((url) => addProblem(url, `Shared title (${countOf(shared.urls.length, "page")})`));
  }

  const header = ["URL", "Type", "Title", "Words", "Problems", "Key sentence 1", "Key sentence 2",
    "Key sentence 3", "Detail"];
  const rows = [...pages.values()].map((page) => [
    page.url, STATUS_LABELS[page.status], page.title, page.status === "CRAWLED" ? page.wordCount : "",
    (problems.get(page.url) ?? []).join("; "), ...[0, 1, 2].map((i) => page.keySentences[i] ?? ""),
    page.detail,
  ]);
  return [header, ...rows];
}

function toCsv(rows) {
  return rows.map((row) => row.map(toCsvCell).join(",")).join("\r\n");
}

function toCsvCell(value) {
  let text = String(value);
  // Spreadsheets run cells that start like a formula, and this text comes from foreign websites.
  if (/^[=+\-@\t\r]/.test(text)) {
    text = `'${text}`;
  }
  return `"${text.replaceAll('"', '""')}"`;
}
