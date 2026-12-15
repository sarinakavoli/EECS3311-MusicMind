#!/usr/bin/env bash
# Rebuild docs/report/stage3-report.pdf from stage3-report.html with headless Chrome.
# Usage: docs/report/build-stage3-report.sh   (run from anywhere)
set -euo pipefail
HERE="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
CHROME="${CHROME:-/Applications/Google Chrome.app/Contents/MacOS/Google Chrome}"

if [ ! -x "$CHROME" ]; then
  echo "Chrome not found at: $CHROME (set CHROME=/path/to/chrome)" >&2
  exit 1
fi

URL="$(python3 -c 'import pathlib,sys; print(pathlib.Path(sys.argv[1]).resolve().as_uri())' "$HERE/stage3-report.html")"
"$CHROME" --headless --disable-gpu --no-pdf-header-footer \
  --print-to-pdf="$HERE/stage3-report.pdf" "$URL"
echo "Wrote $HERE/stage3-report.pdf"
