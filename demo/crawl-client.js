// Stands in for the server in the GitHub Pages demo, in place of
// src/main/resources/web/crawl-client.js. It replays the audit of the demo site that
// demo/build-pages.sh recorded, so the form is fixed to that site: nothing else can be crawled.

const RECORDING = "recording.ndjson";
// build-pages.sh writes this in place of the local address the site had while it was recorded.
const SITE_PLACEHOLDER = "{site}/";
const SITE = new URL("site/", document.baseURI).href;
const SOURCE_CODE = "https://github.com/HasanatJahan/Multithreaded-Web-Crawler#web-interface";
// Slow enough to see pages arrive one by one, as they do in a real crawl.
const MESSAGE_INTERVAL_MS = 150;

const form = document.querySelector("#crawl-form");
form.url.value = SITE;
for (const field of [form.url, form.maxPages, form.maxDepth]) {
  field.readOnly = true;
}
const sourceLink = document.createElement("a");
sourceLink.href = SOURCE_CODE;
sourceLink.textContent = "run it on your computer";
document.querySelector(".lede").append(
  " This demo replays a recorded audit of a made-up bakery site. To audit your own site, ", sourceLink, ".");
// Module scripts all run before DOMContentLoaded, so app.js is listening for the submit by then.
document.addEventListener("DOMContentLoaded", () => form.requestSubmit());

/** Yields the recorded messages, as the server sent them: the crawl ID, each visited URL, then the report. */
export async function* crawl(request, signal) {
  const response = await fetch(RECORDING, { signal });
  if (!response.ok) {
    throw new Error(`the recorded audit could not be loaded (HTTP ${response.status}).`);
  }
  const lines = (await response.text()).replaceAll(SITE_PLACEHOLDER, SITE).split("\n");
  for (const line of lines.filter((line) => line !== "")) {
    await pause(MESSAGE_INTERVAL_MS, signal);
    yield JSON.parse(line);
  }
}

/** @returns {Promise<boolean>} false: there is no crawl to stop, so app.js ends the replay */
export async function requestStop() {
  return false;
}

function pause(milliseconds, signal) {
  return new Promise((resolve, reject) => {
    const timer = setTimeout(resolve, milliseconds);
    signal.addEventListener("abort", () => {
      clearTimeout(timer);
      reject(signal.reason);
    }, { once: true });
  });
}
