#!/usr/bin/env bash
# Vydání APK: testy + build → releases/iris-vNN.apk + sha256 → instalace do všech připojených
# zařízení → řádek do docs/PROGRESS.md.
#
# Použití:
#   bash tools/release.sh "co je nového"          # číslo verze = nejvyšší vNN v PROGRESS.md / releases + 1
#   VERSION=30 bash tools/release.sh "poznámka"   # vlastní číslo
#   NO_INSTALL=1 bash tools/release.sh "…"         # jen build, bez adb
#
# Instaluje se `adb install -r`. Když má zařízení aplikaci podepsanou jiným klíčem (APK z jiného
# počítače), instalace selže – skript to vypíše a pokračuje (odinstalovat ručně, smaže data aplikace).
set -euo pipefail
cd "$(dirname "$0")/.."

NOTE="${1:-}"
if [[ -z "$NOTE" ]]; then
  echo "Použití: bash tools/release.sh \"co je v této verzi nového\"" >&2
  exit 2
fi

mkdir -p releases

if [[ -z "${VERSION:-}" ]]; then
  last=$( { grep -ohE '(druhe-oci|iris)-v[0-9]+' docs/PROGRESS.md docs/HANDOFF.md 2>/dev/null || true
            ls releases 2>/dev/null | grep -oE '(druhe-oci|iris)-v[0-9]+' || true
            grep -ohE 'APK v[0-9]+' docs/PROGRESS.md docs/HANDOFF.md 2>/dev/null || true; } \
          | grep -oE '[0-9]+$' | sort -n | tail -1)
  VERSION=$(( ${last:-0} + 1 ))
fi
NAME="iris-v${VERSION}.apk"
OUT="releases/${NAME}"
if [[ -e "$OUT" ]]; then
  echo "✗ $OUT už existuje – zvol jiné VERSION." >&2
  exit 1
fi

echo "▶ testy a build (v${VERSION})"
./gradlew :core:test assembleDebug --console=plain -q

cp app/build/outputs/apk/debug/app-debug.apk "$OUT"
if command -v sha256sum >/dev/null; then SHA=$(sha256sum "$OUT" | cut -d' ' -f1)
else SHA=$(shasum -a 256 "$OUT" | cut -d' ' -f1); fi
echo "$SHA  $NAME" > "$OUT.sha256"
COMMIT=$(git rev-parse --short HEAD)
DIRTY=$(git status --porcelain --untracked-files=no | grep -q . && echo " +neuložené změny" || true)
echo "✓ $OUT  sha256 ${SHA:0:16}…  (commit $COMMIT$DIRTY)"

INSTALLED=()
if [[ -z "${NO_INSTALL:-}" ]] && command -v adb >/dev/null; then
  while read -r serial state; do
    [[ "$state" == "device" ]] || continue
    model=$(adb -s "$serial" shell getprop ro.product.model 2>/dev/null | tr -d '\r')
    if adb -s "$serial" install -r "$OUT" >/tmp/druheoci-install.log 2>&1; then
      echo "✓ nainstalováno: $model ($serial)"
      INSTALLED+=("$model")
    else
      echo "✗ instalace selhala: $model ($serial): $(tail -1 /tmp/druheoci-install.log)"
    fi
  done < <(adb devices | tail -n +2)
fi

where=""
if (( ${#INSTALLED[@]} > 0 )); then where=" Nainstalováno: $(IFS=', '; echo "${INSTALLED[*]}")."; fi
LINE="- **APK v${VERSION}** (\`${NAME}\`, sha256 začíná \`${SHA:0:16}\`, commit \`${COMMIT}\`${DIRTY}) – ${NOTE}${where}"

# Řádek pod první nadpis dne (## …) – nejnovější nahoře.
python3 - "$LINE" <<'EOF'
import sys, pathlib
p = pathlib.Path("docs/PROGRESS.md")
lines = p.read_text().split("\n")
idx = next((i for i, l in enumerate(lines) if l.startswith("## ")), None)
if idx is None:
    lines += ["", sys.argv[1]]
else:
    lines[idx + 1:idx + 1] = ["", sys.argv[1]]
p.write_text("\n".join(lines))
EOF
echo "✓ zapsáno do docs/PROGRESS.md"
