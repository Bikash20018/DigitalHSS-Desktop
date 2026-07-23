#!/usr/bin/env bash
# One-command build of the professional Digital HSS Windows installer.
#   1. Gradle: build the app jar + collect all runtime deps (JavaFX, gson, pdfbox)
#   2. jpackage: bundle a trimmed Java runtime into a self-contained app image
#   3. Inno Setup (ISCC): wrap the app image in a branded install wizard
#   4. Sign the installer (Trusted Signing preferred; PFX as fallback)
#
# Result: release/DigitalHSS-Setup-<version>.exe
#
# Prereqs (one-time): Temurin JDK 21 + Inno Setup 6 (installed via winget).
#
# Signing options (set env vars before running):
#   Trusted Signing (preferred — chains to MS Trusted Root):
#     TRUSTED_SIGNING=1
#     AZURE_CLIENT_ID, AZURE_CLIENT_SECRET, AZURE_TENANT_ID   (service principal)
#     OR just run `az login` first (interactive login also works)
#     Endpoint/account/profile are read from packaging/trusted-signing.json
#
#   PFX fallback (self-signed — NOT accepted by Microsoft Store):
#     PFX_PASS=<password>      (never hard-code; set in the shell)
#     PFX=<path>               (defaults to packaging/codesign.pfx)

set -euo pipefail
cd "$(dirname "$0")/.."

# --- Toolchain locations (override via env if yours differ) -----------------
JBR="${JBR:-/c/Program Files/Android/Android Studio/jbr}"
JDK="${JDK:-/c/Program Files/Eclipse Adoptium/jdk-21.0.11.10-hotspot}"
ISCC="${ISCC:-/c/Users/ACER/AppData/Local/Programs/Inno Setup 6/ISCC.exe}"
SIGNTOOL="${SIGNTOOL:-/c/Program Files (x86)/Windows Kits/10/bin/10.0.26100.0/x64/signtool.exe}"

VERSION="4.17.0"
APP_NAME="Digital HSS"
MAIN_JAR="DigitalHSS-Desktop-${VERSION}.jar"
INSTALLER="release/DigitalHSS-Setup-${VERSION}.exe"

echo "==> [1/5] Generating icon + wizard art"
"$JDK/bin/java.exe" packaging/GenIcon.java packaging
cp packaging/icon.png src/main/resources/icon.png
"$JDK/bin/java.exe" packaging/GenWizardImages.java packaging

echo "==> [2/5] Gradle: jar + collect dependencies"
JAVA_HOME="$JBR" ./gradlew clean collectDeps --console=plain

echo "==> [3/5] jpackage: self-contained app image (bundled JRE)"
rm -rf build/jpackage
"$JDK/bin/jpackage.exe" \
  --type app-image \
  --name "$APP_NAME" \
  --app-version "$VERSION" \
  --vendor "Haraiya Secondary School" \
  --description "Digital HSS — school management for students and teachers" \
  --input build/app-input \
  --main-jar "$MAIN_JAR" \
  --main-class com.bikash.digitalhss.desktop.Launcher \
  --icon packaging/icon.ico \
  --dest build/jpackage \
  --java-options "-Dfile.encoding=UTF-8" \
  --add-modules java.base,java.desktop,jdk.unsupported,java.logging,java.scripting,java.xml,java.naming,java.net.http,java.sql,java.management,jdk.crypto.ec,jdk.crypto.cryptoki,jdk.jsobject,java.datatransfer,java.prefs,java.security.jgss

if [[ "${TRUSTED_SIGNING:-0}" == "1" ]]; then
  # Store cert docs highly recommend every PE inside the package be signed too —
  # an unsigned launcher exe trips SmartScreen/Smart App Control on first run.
  echo "==> [3.5/5] Code-sign the app launcher (Trusted Signing)"
  LAUNCHER_W="$(cygpath -w "build/jpackage/$APP_NAME/$APP_NAME.exe")"
  powershell.exe -Command "
    & '$(cygpath -w "$SIGNTOOL")' sign /fd SHA256 \`
      /tr 'http://timestamp.acs.microsoft.com' /td SHA256 \`
      /dlib '$(cygpath -w "packaging/Azure.CodeSigning.Dlib.dll")' /dmdf '$(cygpath -w "packaging/trusted-signing.json")' \`
      /d 'Digital HSS - Haraiya Secondary School' \`
      '$LAUNCHER_W'
    if (\$LASTEXITCODE -ne 0) { exit \$LASTEXITCODE }
  "
fi

echo "==> [4/5] Inno Setup: build branded installer"
"$ISCC" packaging/installer.iss

echo "==> [5/5] Code-sign the installer"

# PowerShell can't resolve MSYS-style paths (/c/...) — hand it the Windows form.
SIGNTOOL_W="$(cygpath -w "$SIGNTOOL")"

if [[ "${TRUSTED_SIGNING:-0}" == "1" ]]; then
  # --- Azure Trusted Signing (preferred — chains to Microsoft Trusted Root) --
  DLIB="packaging/Azure.CodeSigning.Dlib.dll"
  META="packaging/trusted-signing.json"
  if [[ ! -f "$DLIB" ]]; then
    echo "ERROR: $DLIB not found. Run: powershell -File packaging/setup-trusted-signing.ps1"
    exit 1
  fi
  echo "  Signing with Azure Trusted Signing..."
  powershell.exe -Command "
    & '$SIGNTOOL_W' sign /fd SHA256 \`
      /tr 'http://timestamp.acs.microsoft.com' /td SHA256 \`
      /dlib '$DLIB' /dmdf '$META' \`
      /d 'Digital HSS - Haraiya Secondary School' \`
      '$INSTALLER'
    if (\$LASTEXITCODE -ne 0) { exit \$LASTEXITCODE }
    Write-Host 'Trusted Signing OK'
  "
else
  # --- PFX fallback (self-signed — for internal testing only) ----------------
  PFX="${PFX:-packaging/codesign.pfx}"
  if [[ -z "${PFX_PASS:-}" ]]; then
    echo "ERROR: PFX_PASS env var is not set."
    echo "  For Store-compliant signing: set TRUSTED_SIGNING=1 and run setup-trusted-signing.ps1 first."
    echo "  For local testing only:      export PFX_PASS=<your-pfx-password>"
    exit 1
  fi
  echo "  WARNING: Signing with self-signed PFX. Not accepted by Microsoft Store."
  echo "           Set TRUSTED_SIGNING=1 for a Store-accepted signature."
  powershell.exe -Command "
    \$r = & '$SIGNTOOL_W' sign /fd SHA256 /f '$PFX' /p \$env:PFX_PASS \`
           /d 'Digital HSS - Haraiya Secondary School' \`
           /t 'http://timestamp.digicert.com' '$INSTALLER' 2>&1
    if (\$LASTEXITCODE -ne 0) {
        & '$SIGNTOOL_W' sign /fd SHA256 /f '$PFX' /p \$env:PFX_PASS \`
           /d 'Digital HSS - Haraiya Secondary School' '$INSTALLER'
    } else { Write-Host \$r }
  "
fi

echo
echo "Done -> ${INSTALLER}"
echo
echo "Microsoft Store (Partner Center -> Packages -> Installer parameters):"
echo "  /VERYSILENT /SUPPRESSMSGBOXES /NORESTART /CURRENTUSER"
echo "Checklist: packaging/STORE-SUBMISSION.md"
