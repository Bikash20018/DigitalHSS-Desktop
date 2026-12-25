# Microsoft Store submission — Digital HSS (Win32 EXE / MSI flow)

Product: **DigitalHSS** · Product ID: `0ce24d59-1e0b-4744-abeb-9fceb214d686` · Publisher: Bikash Chhetri

## Current status — resubmission 4.17.0 (as of 2026-07-17)

Version bumped **4.16.2 → 4.17.0** (must be higher than the previous Store submission).

### What’s new in 4.17.0

- Enter Marks: filter classes/subjects by teacher access (same as Android/web)
- Admin-only tools: Marking, Controller, Feedback Replies, Teacher Access
- View Reports PDF aligned with Android (BS date, faded logo, 2-row headers, class average, signatures, coordinator by class)
- Dirty mark save + grouped Activity Log (already present, kept)

### Packages built (local)

| Package | Path | Size | Signature |
|---|---|---|---|
| **MSI (Store package URL)** | `downloads/DigitalHSS-4.17.0.msi` | ~73 MB | self-signed (Valid) |
| Setup EXE (direct download) | `downloads/DigitalHSS-Setup-4.17.0.exe` | ~64 MB | self-signed (Valid) |
| MSIX test (sideload) | `downloads/DigitalHSS-4.17.0-TEST.msix` | ~73 MB | self-signed (Valid) |

### Microsoft Store package URL (recommended — standalone EXE installer)

After you commit + push `downloads/DigitalHSS-Setup-4.17.0.exe` (or the corresponding .msi) to the GitHub Pages repo, use this in Partner Center → Packages:

| Field | Value |
|---|---|
| **Package URL** | `https://bikash20018.github.io/DigitalHSS-Desktop/downloads/DigitalHSS-Setup-4.17.0.exe` |
| **Installer parameters** (EXE) | `/VERYSILENT /SUPPRESSMSGBOXES /NORESTART /CURRENTUSER` |
| **Success return code** | `0` |
| Silent command | `DigitalHSS-Setup-4.17.0.exe /VERYSILENT /SUPPRESSMSGBOXES /NORESTART /CURRENTUSER` |

### EXE path (alternate)

| Field | Value |
|---|---|
| **Package URL** | `https://bikash20018.github.io/DigitalHSS-Desktop/downloads/DigitalHSS-Setup-4.17.0.exe` |
| **Installer parameters** | `/VERYSILENT /SUPPRESSMSGBOXES /NORESTART /CURRENTUSER` |
| **Success return code** | `0` |

### Signing note (important)

Packages are currently signed with the school’s **self-signed** certificate (thumbprint `3F3C87AB…`).  
Microsoft Store / Smart App Control may still reject self-signed EXEs on some devices. For a fully trusted signature:

1. Finish Azure Trusted Signing setup (`packaging/trusted-signing.json` still has placeholders)
2. Rebuild with `TRUSTED_SIGNING=1 packaging/build-installer.sh`

**MSI packages** submitted via Partner Center’s package URL flow are what this product has used recently; self-signed MSI can still fail certification if Smart App Control blocks the installer. Trusted Signing remains the durable fix for EXE/MSI Win32 products.

### Partner Center checklist

1. Push `downloads/DigitalHSS-4.17.0.msi` (and optional EXE) to GitHub Pages — **never overwrite** an older submitted filename
2. Open submission → Packages → paste Package URL + installer parameters above
3. Notes for certification: include Product ID and silent command
4. Submit for certification

### Previous release (do not resubmit)

`https://bikash20018.github.io/DigitalHSS-Desktop/downloads/DigitalHSS-4.16.2.msi`
