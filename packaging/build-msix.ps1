<#
.SYNOPSIS
  Build a signed MSIX package from the existing jpackage app image.

.DESCRIPTION
  1. Reads the Publisher from AppxManifest.xml
  2. Generates all required Store tile / splash assets (resized from icon.png)
  3. Stages the MSIX layout under build/msix-staging
  4. Runs makeappx.exe to create release/DigitalHSS-4.15.0.msix
  5. Signs with a self-signed dev cert whose subject matches the Publisher
     (accepted by Partner Center; the Store re-signs for public distribution)

.NOTES
  Run AFTER build-installer.sh (which generates icon.png via GenIcon.java).
  Pass -TrustedSigning to sign via Azure Trusted Signing instead of a dev cert.
#>
param(
    [switch]$TrustedSigning
)

Set-StrictMode -Version Latest
$ErrorActionPreference = "Stop"

$ROOT       = Split-Path $PSScriptRoot -Parent
$PACKAGING  = $PSScriptRoot
$JPACKAGE   = Join-Path $ROOT "build\jpackage\Digital HSS"
$STAGING    = Join-Path $ROOT "build\msix-staging"
$RELEASE    = Join-Path $ROOT "release"
$MANIFEST   = Join-Path $PACKAGING "AppxManifest.xml"
$ICON_SRC   = Join-Path $PACKAGING "icon.png"
$VERSION    = "4.16.3"

$MAKEAPPX   = "C:\Program Files (x86)\Windows Kits\10\bin\10.0.26100.0\x86\makeappx.exe"
$SIGNTOOL   = "C:\Program Files (x86)\Windows Kits\10\bin\10.0.26100.0\x64\signtool.exe"

# ---------------------------------------------------------------------------
function Write-Step { param($n, $text) Write-Host "`n==> [$n] $text" -ForegroundColor Cyan }

# ---------------------------------------------------------------------------
Write-Step "0/6" "Pre-flight checks"

if (-not (Test-Path $JPACKAGE)) {
    throw "jpackage output not found at '$JPACKAGE'. Run build-installer.sh first."
}
if (-not (Test-Path $ICON_SRC)) {
    throw "icon.png not found at '$PACKAGING'. Run build-installer.sh first (step 1 generates it)."
}
if (-not (Test-Path $MAKEAPPX)) {
    throw "makeappx.exe not found. Install Windows SDK 10.0.26100 via Visual Studio Installer or winget."
}

# Validate manifest placeholders
$manifestXml = [xml](Get-Content $MANIFEST -Encoding UTF8)
$publisher   = $manifestXml.Package.Identity.Publisher
$identName   = $manifestXml.Package.Identity.Name

if ($publisher -eq "STORE_PUBLISHER_CN" -or $identName -eq "STORE_IDENTITY_NAME") {
    Write-Host @"

  *** ACTION REQUIRED ***
  Update packaging/AppxManifest.xml with your Partner Center identity:
    1. Go to https://partner.microsoft.com/en-us/dashboard
    2. Open your app -> Packages -> Package identity
    3. Replace STORE_IDENTITY_NAME  with the Name shown there
    4. Replace STORE_PUBLISHER_CN   with the Publisher shown there (CN=...)
  Then re-run this script.

"@ -ForegroundColor Yellow
    exit 1
}

Write-Host "  Publisher : $publisher"
Write-Host "  Identity  : $identName"

# ---------------------------------------------------------------------------
Write-Step "1/6" "Generating MSIX tile and splash assets"

Add-Type -AssemblyName System.Drawing

$ASSETS = Join-Path $STAGING "Assets"
Remove-Item $STAGING -Recurse -Force -ErrorAction SilentlyContinue
New-Item -ItemType Directory $ASSETS -Force | Out-Null

function New-ScaledAsset {
    param([string]$dest, [int]$w, [int]$h, [string]$src)
    $srcImg = [System.Drawing.Image]::FromFile($src)
    $bmp    = New-Object System.Drawing.Bitmap($w, $h)
    $g      = [System.Drawing.Graphics]::FromImage($bmp)
    $g.SmoothingMode      = [System.Drawing.Drawing2D.SmoothingMode]::HighQuality
    $g.InterpolationMode  = [System.Drawing.Drawing2D.InterpolationMode]::HighQualityBicubic
    $g.PixelOffsetMode    = [System.Drawing.Drawing2D.PixelOffsetMode]::HighQuality
    $g.DrawImage($srcImg, 0, 0, $w, $h)
    $g.Dispose(); $srcImg.Dispose()
    $bmp.Save($dest, [System.Drawing.Imaging.ImageFormat]::Png)
    $bmp.Dispose()
    Write-Host "  $([System.IO.Path]::GetFileName($dest)) (${w}x${h})"
}

function New-TileAsset {
    param([string]$dest, [int]$w, [int]$h, [string]$src, [string]$bg = "#1565C0")
    $bgColor = [System.Drawing.ColorTranslator]::FromHtml($bg)
    $bmp = New-Object System.Drawing.Bitmap($w, $h)
    $g   = [System.Drawing.Graphics]::FromImage($bmp)
    $g.Clear($bgColor)
    # Draw logo centred, leaving 10% padding
    $pad  = [int]([Math]::Min($w, $h) * 0.10)
    $lw   = $w - 2 * $pad
    $lh   = $h - 2 * $pad
    $icon = [System.Drawing.Image]::FromFile($src)
    $g.SmoothingMode     = [System.Drawing.Drawing2D.SmoothingMode]::HighQuality
    $g.InterpolationMode = [System.Drawing.Drawing2D.InterpolationMode]::HighQualityBicubic
    $g.DrawImage($icon, $pad, $pad, $lw, $lh)
    $g.Dispose(); $icon.Dispose()
    $bmp.Save($dest, [System.Drawing.Imaging.ImageFormat]::Png)
    $bmp.Dispose()
    Write-Host "  $([System.IO.Path]::GetFileName($dest)) (${w}x${h})"
}

New-ScaledAsset (Join-Path $ASSETS "Square44x44Logo.png")    44  44  $ICON_SRC
New-ScaledAsset (Join-Path $ASSETS "Square150x150Logo.png") 150 150 $ICON_SRC
New-ScaledAsset (Join-Path $ASSETS "StoreLogo.png")          50  50  $ICON_SRC
New-TileAsset   (Join-Path $ASSETS "Wide310x150Logo.png")   310 150 $ICON_SRC
New-TileAsset   (Join-Path $ASSETS "SplashScreen.png")      620 300 $ICON_SRC

# ---------------------------------------------------------------------------
Write-Step "2/6" "Staging MSIX layout"

Copy-Item $MANIFEST (Join-Path $STAGING "AppxManifest.xml")
Copy-Item (Join-Path $JPACKAGE "*") $STAGING -Recurse -Force
Write-Host "  Staged from: $JPACKAGE"

# ---------------------------------------------------------------------------
Write-Step "3/6" "Building MSIX with makeappx"

New-Item -ItemType Directory $RELEASE -Force | Out-Null
$msixPath = Join-Path $RELEASE "DigitalHSS-$VERSION.msix"

& $MAKEAPPX pack /d $STAGING /p $msixPath /nv /o
if ($LASTEXITCODE -ne 0) { throw "makeappx failed." }
Write-Host "  Created: $msixPath"

# ---------------------------------------------------------------------------
Write-Step "4/6" "Code signing"

if ($TrustedSigning) {
    # --- Azure Trusted Signing path -------------------------------------------
    $dlibPath  = Join-Path $PACKAGING "Azure.CodeSigning.Dlib.dll"
    $metaPath  = Join-Path $PACKAGING "trusted-signing.json"

    if (-not (Test-Path $dlibPath)) {
        throw "Azure.CodeSigning.Dlib.dll not found. Run setup-trusted-signing.ps1 first."
    }
    Write-Host "  Using Azure Trusted Signing..."
    & $SIGNTOOL sign /fd sha256 `
        /tr "http://timestamp.acs.microsoft.com" /td sha256 `
        /dlib $dlibPath /dmdf $metaPath `
        $msixPath

} else {
    # --- Self-signed dev cert path (for Store submission) ---------------------
    Write-Host "  Creating self-signed cert with publisher: $publisher"
    $certPfx  = Join-Path $PACKAGING "msix-dev-cert.pfx"
    $certPass = "DigitalHSS_MSIX_Dev_2024!"
    $securePwd = ConvertTo-SecureString $certPass -AsPlainText -Force

    # Reuse existing cert if subject matches
    $existing = Get-ChildItem Cert:\CurrentUser\My |
        Where-Object { $_.Subject -eq $publisher } |
        Select-Object -First 1

    if ($existing) {
        Write-Host "  Reusing existing cert: $($existing.Thumbprint)"
        Export-PfxCertificate -Cert $existing -FilePath $certPfx -Password $securePwd -Force | Out-Null
    } else {
        $cert = New-SelfSignedCertificate `
            -Type Custom `
            -Subject $publisher `
            -KeyUsage DigitalSignature `
            -FriendlyName "Digital HSS MSIX Dev" `
            -CertStoreLocation "Cert:\CurrentUser\My" `
            -TextExtension @("2.5.29.37={text}1.3.6.1.5.5.7.3.3", "2.5.29.19={text}")
        Export-PfxCertificate -Cert $cert -FilePath $certPfx -Password $securePwd | Out-Null
        Write-Host "  New cert: $($cert.Thumbprint)"
    }

    & $SIGNTOOL sign /fd sha256 /f $certPfx /p $certPass `
        /tr "http://timestamp.digicert.com" /td sha256 `
        /d "Digital HSS - Haraiya Secondary School" `
        $msixPath
}

if ($LASTEXITCODE -ne 0) { throw "signtool failed." }

# ---------------------------------------------------------------------------
Write-Step "5/6" "Verifying signature"
$sig = Get-AuthenticodeSignature $msixPath
Write-Host "  Status : $($sig.Status)"
if ($sig.SignerCertificate) {
    Write-Host "  Subject: $($sig.SignerCertificate.Subject)"
}

# ---------------------------------------------------------------------------
Write-Step "6/6" "Done"
$size = [math]::Round((Get-Item $msixPath).Length / 1MB, 1)
Write-Host @"

  Output : $msixPath  ($size MB)
  Signed : $($sig.Status)

  NEXT STEPS:
  1. Go to https://partner.microsoft.com/en-us/dashboard
  2. Open your app submission -> Packages
  3. Upload: $msixPath
  4. Microsoft signs and re-packages for public distribution.

"@ -ForegroundColor Green
