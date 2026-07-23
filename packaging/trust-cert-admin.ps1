# Imports the Digital HSS dev signing cert into LocalMachine trusted stores.
# This is needed once to sideload the TEST MSIX locally.
# Not required for Store distribution — Microsoft signs that with their own cert.

if (-NOT ([Security.Principal.WindowsPrincipal][Security.Principal.WindowsIdentity]::GetCurrent()).IsInRole([Security.Principal.WindowsBuiltInRole]"Administrator")) {
    # Re-launch as admin — triggers UAC prompt
    Start-Process powershell.exe "-NoProfile -ExecutionPolicy Bypass -File `"$PSCommandPath`"" -Verb RunAs
    exit
}

$certPath = Join-Path $PSScriptRoot "codesign.cer"
$thumb    = "3F3C87ABD1CCF0B65AF07FBC100211FCC3AC61CE"

foreach ($storeName in @("Root", "TrustedPeople")) {
    $store = New-Object System.Security.Cryptography.X509Certificates.X509Store($storeName, "LocalMachine")
    $store.Open("ReadWrite")
    $already = $store.Certificates | Where-Object { $_.Thumbprint -eq $thumb }
    if (-not $already) {
        $cert = New-Object System.Security.Cryptography.X509Certificates.X509Certificate2($certPath)
        $store.Add($cert)
        Write-Host "Added to LocalMachine\$storeName"
    } else {
        Write-Host "Already in LocalMachine\$storeName"
    }
    $store.Close()
}

Write-Host ""
Write-Host "Done. You can now install the TEST MSIX." -ForegroundColor Green
Write-Host "Run: Add-AppxPackage '$PSScriptRoot\..\release\DigitalHSS-4.15.0-TEST.msix'"
Read-Host "Press Enter to close"
