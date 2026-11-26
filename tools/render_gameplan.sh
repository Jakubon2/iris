#!/usr/bin/env bash
# Vyrenderuje docs/gameplan.html → docs/GAMEPLAN.pdf (A4) přes Chrome v headless režimu.
# Použití: bash tools/render_gameplan.sh   (jiný Chrome: CHROME=/cesta/k/chrome bash tools/render_gameplan.sh)
set -euo pipefail
cd "$(dirname "$0")/.."
CHROME="${CHROME:-/Applications/Google Chrome.app/Contents/MacOS/Google Chrome}"
TMP_DIR="$(mktemp -d)"
trap 'rm -rf "$TMP_DIR"' EXIT
# gameplan.html je obsah bez <html>/<head> (tak ho chce i webová verze) – pro tisk ho obalíme kostrou.
{
  printf '<!doctype html><html lang="cs"><head><meta charset="utf-8">'
  printf '<meta name="viewport" content="width=device-width,initial-scale=1">'
  printf '<base href="file://%s/docs/">' "$PWD"
  cat docs/gameplan.html
  printf '</html>\n'
} > "$TMP_DIR/gameplan.html"
"$CHROME" --headless=new --disable-gpu --no-pdf-header-footer --run-all-compositor-stages-before-draw \
  --virtual-time-budget=8000 --print-to-pdf="$PWD/docs/GAMEPLAN.pdf" "file://$TMP_DIR/gameplan.html" 2>/dev/null
echo "hotovo: docs/GAMEPLAN.pdf ($(du -h docs/GAMEPLAN.pdf | cut -f1))"
