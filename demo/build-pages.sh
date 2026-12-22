#!/usr/bin/env bash
# Builds the GitHub Pages demo into the given folder: the web interface, with the server replaced
# by a replay of a real audit of demo/site, which this script records with the current code.
# Run ./gradlew installDist first. To preview the result: python3 -m http.server -d <folder>
set -euo pipefail

output=${1:?usage: demo/build-pages.sh <output folder>}
repository=$(cd "$(dirname "$0")/.." && pwd)
web=$repository/src/main/resources/web
site_port=8099
app_port=8098
recorded_site=http://127.0.0.1:$site_port/
# demo/crawl-client.js replaces this with the address the site is served at on Pages.
site_placeholder='{site}/'

rm -rf "$output"
mkdir -p "$output"
cp "$web/index.html" "$web/app.js" "$web/style.css" "$repository/demo/crawl-client.js" "$output/"
cp -R "$repository/demo/site" "$output/site"

python3 -m http.server --bind 127.0.0.1 --directory "$repository/demo/site" "$site_port" > /dev/null 2>&1 &
site_server=$!
"$repository/build/install/multithreaded-web-crawler/bin/multithreaded-web-crawler" serve --port "$app_port" > /dev/null &
app_server=$!
trap 'kill "$site_server" "$app_server" 2> /dev/null' EXIT

wait_for() {
  for _ in $(seq 100); do
    curl -sf -o /dev/null "$1" && return
    sleep 0.2
  done
  echo "No response from $1" >&2
  exit 1
}
wait_for "$recorded_site"
wait_for "http://127.0.0.1:$app_port/"

# 50 pages and link depth 3 are the form's defaults, which the demo shows.
curl -sf -X POST "http://127.0.0.1:$app_port/api/crawl" \
    -d "{\"url\": \"$recorded_site\", \"maxPages\": 50, \"maxDepth\": 3}" \
  | sed "s#$recorded_site#$site_placeholder#g" > "$output/recording.ndjson"

# A crawl that failed sends no report, and the demo would only show an error.
if ! tail -n 1 "$output/recording.ndjson" | grep -q '"report"'; then
  echo "The recorded audit has no report" >&2
  exit 1
fi
echo "Built the demo in $output, from an audit of $(grep -c '^{"url"' "$output/recording.ndjson") URLs"
