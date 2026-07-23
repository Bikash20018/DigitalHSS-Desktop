<#
.SYNOPSIS
  One-time setup: installs Azure Trusted Signing tooling and downloads the signing DLL.

.DESCRIPTION
  Run this once before using build-installer.sh or build-msix.ps1 -TrustedSigning.
  Requires you to have already created a Trusted Signing account in Azure Portal.

.NOTES
  Azure Trusted Signing costs ~$9.99/month (Public Trust tier).
  Setup guide: https://learn.microsoft.com/azure/trusted-signing/quickstart
#>
Set-StrictMode -Version Latest
$ErrorActionPreference = "Stop"

$PACKAGING = $PSScriptRoot
$DLIB_DEST = Join-Path $PACKAGING "Azure.CodeSigning.Dlib.dll"

function Write-Step { param($n, $t) Write-Host "`n==> [$n] $t" -ForegroundColor Cyan }

# ---------------------------------------------------------------------------
Write-Step "1/4" "Checking Azure CLI"

$azCmd = Get-Command az -ErrorAction SilentlyContinue
if (-not $azCmd) {
    Write-Host "  Installing Azure CLI via winget..." -ForegroundColor Yellow
    winget install --id Microsoft.AzureCLI -e --accept-package-agreements --accept-source-agreements --silent
    # Refresh PATH
    $env:Path = [System.Environment]::GetEnvironmentVariable("Path","Machine") + ";" +
                [System.Environment]::GetEnvironmentVariable("Path","User")
}
$azVersion = & az version --output tsv 2>$null | Select-String "azure-cli" | ForEach-Object { $_ -split '\t' | Select-Object -First 1 }
Write-Host "  Azure CLI: $azVersion"

# ---------------------------------------------------------------------------
Write-Step "2/4" "Azure login"

$account = & az account show --output json 2>$null | ConvertFrom-Json
if (-not $account) {
    Write-Host "  Opening browser for Azure login..."
    & az login --output table
} else {
    Write-Host "  Already logged in as: $($account.user.name)"
    Write-Host "  Subscription: $($account.name)"
}

# ---------------------------------------------------------------------------
Write-Step "3/4" "Downloading Trusted Signing Client NuGet package"

if (Test-Path $DLIB_DEST) {
    Write-Host "  Azure.CodeSigning.Dlib.dll already present — skipping download."
} else {
    $tmpDir = Join-Path $env:TEMP "TrustedSigningSetup_$(Get-Random)"
    $pkgDir = Join-Path $tmpDir "packages"
    New-Item -ItemType Directory $tmpDir -Force | Out-Null

    # Minimal project file to trigger NuGet restore
    @"
<Project Sdk="Microsoft.NET.Sdk">
  <PropertyGroup>
    <TargetFramework>net8.0-windows</TargetFramework>
    <Nullable>enable</Nullable>
  </PropertyGroup>
  <ItemGroup>
    <PackageReference Include="Microsoft.Trusted.Signing.Client" Version="1.0.*" />
  </ItemGroup>
</Project>
"@ | Set-Content (Join-Path $tmpDir "setup.csproj")

    Write-Host "  Running dotnet restore to fetch package..."
    dotnet restore (Join-Path $tmpDir "setup.csproj") --packages $pkgDir --verbosity quiet

    $dlib = Get-ChildItem $pkgDir -Recurse -Filter "Azure.CodeSigning.Dlib.dll" |
        Where-Object { $_.FullName -match "win-x64|x64" } |
        Select-Object -First 1

    if (-not $dlib) {
        # Fallback: any arch
        $dlib = Get-ChildItem $pkgDir -Recurse -Filter "Azure.CodeSigning.Dlib.dll" |
            Select-Object -First 1
    }

    if (-not $dlib) {
        throw "Azure.CodeSigning.Dlib.dll not found in restored packages. Check NuGet connectivity."
    }

    Copy-Item $dlib.FullName $DLIB_DEST
    Remove-Item $tmpDir -Recurse -Force -ErrorAction SilentlyContinue
    Write-Host "  Saved: $DLIB_DEST"
}

# ---------------------------------------------------------------------------
Write-Step "4/4" "Trusted Signing configuration check"

$meta = Join-Path $PACKAGING "trusted-signing.json"
$cfg  = Get-Content $meta | ConvertFrom-Json

$ready = $true
if ($cfg.CodeSigningAccountName -eq "REPLACE_WITH_YOUR_ACCOUNT_NAME") {
    Write-Host "  [!] Set CodeSigningAccountName in packaging/trusted-signing.json" -ForegroundColor Yellow
    $ready = $false
}
if ($cfg.CertificateProfileName -eq "REPLACE_WITH_YOUR_CERT_PROFILE") {
    Write-Host "  [!] Set CertificateProfileName in packaging/trusted-signing.json" -ForegroundColor Yellow
    $ready = $false
}

if ($ready) {
    Write-Host @"

  Setup complete. Use Trusted Signing by:
    - EXE signing:  run build-installer.sh with TRUSTED_SIGNING=1 in env
    - MSIX signing: powershell -File packaging/build-msix.ps1 -TrustedSigning

"@ -ForegroundColor Green
} else {
    Write-Host @"

  Almost done. Update packaging/trusted-signing.json with your Azure values:
    Endpoint              : https://<region>.codesigning.azure.net/
    CodeSigningAccountName: your Trusted Signing account name
    CertificateProfileName: your certificate profile name

  Find these in Azure Portal -> Trusted Signing -> your account.

"@ -ForegroundColor Yellow
}
