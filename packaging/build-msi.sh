#!/usr/bin/env bash
# Build a Windows MSI installer for Digital HSS from the existing jpackage app image.
#   - jpackage --type msi wraps build/jpackage/"Digital HSS" into an MSI (needs WiX 3.x)
#   - per-user install (no admin / no UAC) -> installs silently with: msiexec /i pkg.msi /qn
#   - signs the MSI by cert THUMBPRINT (cert already in CurrentUser\My) — no PFX password
#
# Prereq: WiX Toolset 3.x (candle.exe/light.exe). Install:
#   winget install --id WiXToolset.WiXToolset -e   (run elevated)
#
# Result: release/DigitalHSS-4.16.3.msi
set -euo pipefail
cd "$(dirname "$0")/.."

JDK="${JDK:-/c/Program Files/Eclipse Adoptium/jdk-21.0.11.10-hotspot}"
SIGNTOOL="${SIGNTOOL:-/c/Program Files (x86)/Windows Kits/10/bin/10.0.26100.0/x64/signtool.exe}"
THUMB="${THUMB:-3F3C87ABD1CCF0B65AF07FBC100211FCC3AC61CE}"

VERSION="4.17.0"
APP_NAME="Digital HSS"
APP_IMAGE="build/jpackage/$APP_NAME"
OUT="release/DigitalHSS-${VERSION}.msi"

# --- Locate WiX (candle/light) and add to PATH if not already there ---------
if ! command -v candle.exe >/dev/null 2>&1; then
  for d in "/c/Program Files (x86)/WiX Toolset v3.14/bin" \
           "/c/Program Files (x86)/WiX Toolset v3.11/bin" \
           "/c/Program Files/WiX Toolset v3.14/bin"; do
    if [[ -f "$d/candle.exe" ]]; then export PATH="$d:$PATH"; break; fi
  done
fi
if ! command -v candle.exe >/dev/null 2>&1; then
  echo "ERROR: WiX (candle.exe) not found. Install: winget install --id WiXToolset.WiXToolset -e (elevated)" >&2
  exit 1
fi
echo "==> WiX: $(command -v candle.exe)"

if [[ ! -d "$APP_IMAGE" ]]; then
  echo "ERROR: app image missing: $APP_IMAGE  (run packaging/build-installer.sh first)" >&2
  exit 1
fi

echo "==> [1/2] jpackage: building MSI from app image"
rm -rf build/msi && mkdir -p build/msi release
"$JDK/bin/jpackage.exe" \
  --type msi \
  --app-image "$APP_IMAGE" \
  --name "$APP_NAME" \
  --app-version "$VERSION" \
  --vendor "Haraiya Secondary School" \
  --description "Digital HSS — school management for students and teachers" \
  --win-per-user-install \
  --win-menu --win-menu-group "Digital HSS" \
  --win-shortcut \
  --dest build/msi

BUILT="$(ls build/msi/*.msi | head -1)"
cp "$BUILT" "$OUT"
echo "  Built: $OUT"

echo "==> [2/2] Signing MSI by thumbprint $THUMB"
SIGNTOOL_W="$(cygpath -w "$SIGNTOOL")"
OUT_W="$(cygpath -w "$OUT")"
powershell.exe -NoProfile -Command "
  & '$SIGNTOOL_W' sign /fd SHA256 /sha1 '$THUMB' \`
    /tr 'http://timestamp.digicert.com' /td SHA256 \`
    /d 'Digital HSS - Haraiya Secondary School' '$OUT_W'
  if (\$LASTEXITCODE -ne 0) {
    & '$SIGNTOOL_W' sign /fd SHA256 /sha1 '$THUMB' /d 'Digital HSS - Haraiya Secondary School' '$OUT_W'
  }
"

echo
echo "Done -> $OUT  ($(du -m "$OUT" | cut -f1) MB)"
echo "Silent install (Store): msiexec /i \"DigitalHSS-${VERSION}.msi\" /qn /norestart"
