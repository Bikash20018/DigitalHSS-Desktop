# Build a fresh Digital HSS MSIX from the existing jpackage app image.
# Signs by cert THUMBPRINT (cert already in CurrentUser\My) — no PFX password.
#
# Params let the same script build either:
#   - a local TEST package (default): test identity, sideload-installable
#   - the real STORE package: pass -IdentityName / -PublisherCN from Partner Center
#
# Usage:
#   powershell -ExecutionPolicy Bypass -File packaging/build-msix-now.ps1
#   powershell -ExecutionPolicy Bypass -File packaging/build-msix-now.ps1 `
#       -IdentityName "HaraiyaSecondarySchool.DigitalHSS" `
#       -PublisherCN "CN=XXXXXXXX-XXXX-XXXX-XXXX-XXXXXXXXXXXX"

param(
    [string]$IdentityName = "HaraiyaSecondarySchool.DigitalHSSTest",
    [string]$PublisherCN  = "CN=Haraiya Secondary School, O=Haraiya Secondary School, L=Rupandehi, C=NP",
    [string]$Version      = "4.16.3",
    [string]$Thumbprint   = "3F3C87ABD1CCF0B65AF07FBC100211FCC3AC61CE",
    [switch]$Store   # when set, output is named ...-STORE.msix (no -TEST suffix)
)

Set-StrictMode -Version Latest
$ErrorActionPreference = "Stop"

$ROOT      = Split-Path $PSScriptRoot -Parent
$PACKAGING = $PSScriptRoot
$JPACKAGE  = Join-Path $ROOT "build\jpackage\Digital HSS"
$STAGING   = Join-Path $ROOT "build\msix-now-staging"
$RELEASE   = Join-Path $ROOT "release"
$ICON_SRC  = Join-Path $PACKAGING "icon.png"
$MAKEAPPX  = "C:\Program Files (x86)\Windows Kits\10\bin\10.0.26100.0\x86\makeappx.exe"
$SIGNTOOL  = "C:\Program Files (x86)\Windows Kits\10\bin\10.0.26100.0\x64\signtool.exe"

$suffix    = if ($Store) { "STORE" } else { "TEST" }
$msixPath  = Join-Path $RELEASE "DigitalHSS-$Version-$suffix.msix"

# --- Pre-flight ------------------------------------------------------------
if (-not (Test-Path $JPACKAGE)) { throw "jpackage image missing: $JPACKAGE  (run build-installer.sh first)" }
if (-not (Test-Path $ICON_SRC)) { throw "icon.png missing: $ICON_SRC" }
if (-not (Test-Path $MAKEAPPX))  { throw "makeappx.exe missing (install Windows SDK 10.0.26100)" }

Write-Host "==> [1/5] Generating tile/splash assets" -ForegroundColor Cyan
Add-Type -AssemblyName System.Drawing
Remove-Item $STAGING -Recurse -Force -ErrorAction SilentlyContinue
New-Item -ItemType Directory (Join-Path $STAGING "Assets") -Force | Out-Null

function New-ScaledAsset {
    param([string]$dest, [int]$w, [int]$h)
    $srcImg = [System.Drawing.Image]::FromFile($ICON_SRC)
    $bmp    = New-Object System.Drawing.Bitmap($w, $h)
    $g      = [System.Drawing.Graphics]::FromImage($bmp)
    $g.SmoothingMode     = [System.Drawing.Drawing2D.SmoothingMode]::HighQuality
    $g.InterpolationMode = [System.Drawing.Drawing2D.InterpolationMode]::HighQualityBicubic
    $g.PixelOffsetMode   = [System.Drawing.Drawing2D.PixelOffsetMode]::HighQuality
    $g.DrawImage($srcImg, 0, 0, $w, $h)
    $g.Dispose(); $srcImg.Dispose()
    $bmp.Save($dest, [System.Drawing.Imaging.ImageFormat]::Png)
    $bmp.Dispose()
    Write-Host ("  " + [System.IO.Path]::GetFileName($dest) + " ${w}x${h}")
}

New-ScaledAsset (Join-Path $STAGING "Assets\Square44x44Logo.png")    44  44
New-ScaledAsset (Join-Path $STAGING "Assets\Square150x150Logo.png") 150 150
New-ScaledAsset (Join-Path $STAGING "Assets\StoreLogo.png")          50  50
New-ScaledAsset (Join-Path $STAGING "Assets\Wide310x150Logo.png")   310 150
New-ScaledAsset (Join-Path $STAGING "Assets\SplashScreen.png")      620 300

Write-Host "==> [2/5] Staging app content" -ForegroundColor Cyan
Copy-Item (Join-Path $JPACKAGE "*") $STAGING -Recurse -Force

Write-Host "==> [3/5] Writing AppxManifest.xml" -ForegroundColor Cyan
Write-Host "  Identity  : $IdentityName"
Write-Host "  Publisher : $PublisherCN"
$manifest = @"
<?xml version="1.0" encoding="utf-8"?>
<Package
  xmlns="http://schemas.microsoft.com/appx/manifest/foundation/windows10"
  xmlns:uap="http://schemas.microsoft.com/appx/manifest/uap/windows10"
  xmlns:rescap="http://schemas.microsoft.com/appx/manifest/foundation/windows10/restrictedcapabilities"
  IgnorableNamespaces="uap rescap">
  <Identity Name="$IdentityName"
            Publisher="$PublisherCN"
            Version="$Version.0"
            ProcessorArchitecture="x64" />
  <Properties>
    <DisplayName>Digital HSS</DisplayName>
    <PublisherDisplayName>Haraiya Secondary School</PublisherDisplayName>
    <Logo>Assets\StoreLogo.png</Logo>
  </Properties>
  <Dependencies>
    <TargetDeviceFamily Name="Windows.Desktop" MinVersion="10.0.17763.0" MaxVersionTested="10.0.26100.0" />
  </Dependencies>
  <Resources><Resource Language="en-us" /></Resources>
  <Applications>
    <Application Id="App" Executable="Digital HSS.exe" EntryPoint="Windows.FullTrustApplication">
      <uap:VisualElements DisplayName="Digital HSS"
        Description="School management for students and teachers at Haraiya Secondary School"
        BackgroundColor="#1565C0"
        Square150x150Logo="Assets\Square150x150Logo.png"
        Square44x44Logo="Assets\Square44x44Logo.png">
        <uap:DefaultTile Wide310x150Logo="Assets\Wide310x150Logo.png" ShortName="Digital HSS" />
        <uap:SplashScreen Image="Assets\SplashScreen.png" BackgroundColor="#1565C0" />
      </uap:VisualElements>
    </Application>
  </Applications>
  <Capabilities>
    <rescap:Capability Name="runFullTrust" />
    <Capability Name="internetClient" />
  </Capabilities>
</Package>
"@
$manifest | Set-Content (Join-Path $STAGING "AppxManifest.xml") -Encoding UTF8

Write-Host "==> [4/5] Packing MSIX (makeappx)" -ForegroundColor Cyan
New-Item $RELEASE -ItemType Directory -Force | Out-Null
& $MAKEAPPX pack /d $STAGING /p $msixPath /nv /o
if ($LASTEXITCODE -ne 0) { throw "makeappx failed" }
$size = [math]::Round((Get-Item $msixPath).Length / 1MB, 1)
Write-Host "  Created: $msixPath ($size MB)"

Write-Host "==> [5/5] Signing by thumbprint $Thumbprint" -ForegroundColor Cyan
& $SIGNTOOL sign /fd sha256 /sha1 $Thumbprint `
    /tr "http://timestamp.digicert.com" /td sha256 `
    /d "Digital HSS - Haraiya Secondary School" `
    $msixPath
if ($LASTEXITCODE -ne 0) {
    Write-Host "  Timestamp server failed; signing without timestamp..." -ForegroundColor Yellow
    & $SIGNTOOL sign /fd sha256 /sha1 $Thumbprint `
        /d "Digital HSS - Haraiya Secondary School" `
        $msixPath
    if ($LASTEXITCODE -ne 0) { throw "signtool failed" }
}

$sig = Get-AuthenticodeSignature $msixPath
Write-Host ""
Write-Host "  Signature : $($sig.Status)" -ForegroundColor Green
Write-Host "  Output    : $msixPath ($size MB)" -ForegroundColor Green
if (-not $Store) {
    Write-Host ""
    Write-Host "  This is a LOCAL TEST package (self-signed, sideload only)." -ForegroundColor Yellow
    Write-Host "  To install for testing: Add-AppxPackage '$msixPath'" -ForegroundColor White
    Write-Host "  (run packaging/trust-cert-admin.ps1 once if Windows rejects the cert)" -ForegroundColor White
}
