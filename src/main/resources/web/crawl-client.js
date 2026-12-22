// Talks to the crawl server. The GitHub Pages demo, which has no server, replaces this file with
// demo/crawl-client.js, so both must export the same functions.

/** Yields the server's messages as they arrive: the crawl ID, each visited URL, then the report. */
export async function* crawl(request, signal) {
  const response = await fetch("api/crawl", { method: "POST", body: JSON.stringify(request), signal });
  if (!response.ok) {
    throw new Error(await response.text());
  }
  yield* readJsonLines(response.body);
}

/** @returns {Promise<boolean>} whether the server stopped the crawl, so that its audit still arrives */
export async function requestStop(crawlId) {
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
