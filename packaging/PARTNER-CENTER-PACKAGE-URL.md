# Partner Center — fix "package URL does not contain Win32 Package"

## Use these exact URLs (copy whole line, no spaces)

### Option A — MSI (preferred for silent Store install)

```
https://raw.githubusercontent.com/Bikash20018/DigitalHSS-Desktop/main/downloads/DigitalHSS-4.17.0.msi
```

Installer parameters:

```
/qn /norestart
```

Success return code: `0`

### Option B — Setup EXE

```
https://bikash20018.github.io/DigitalHSS-Desktop/downloads/DigitalHSS-Setup-4.17.0.exe
```

Installer parameters:

```
/VERYSILENT /SUPPRESSMSGBOXES /NORESTART /CURRENTUSER
```

Success return code: `0`

### Option C — raw GitHub (direct binary, no HTML page)

```
https://raw.githubusercontent.com/Bikash20018/DigitalHSS-Desktop/main/downloads/DigitalHSS-4.17.0.msi
```

Same MSI parameters as Option A.

### Option D — GitHub Release asset (may fail if Store client does not follow redirects)

```
https://github.com/Bikash20018/DigitalHSS-Desktop/releases/download/v4.17.0/DigitalHSS-4.17.0.msi
```

Prefer A or C first.

## Common mistakes that cause that error

1. Pasting the **download page** (`…/DigitalHSS-Desktop/`) instead of the **.msi / .exe file URL**
2. Pasting the **release page** (`…/releases/tag/v4.17.0`) instead of the asset URL
3. Product package type is **EXE** but you pasted an **.msi** (or the reverse) — match them
4. Trailing space or line break in the Package URL field
5. Leaving Installer parameters empty

## Quick check before submit

Open the package URL in a private browser window:

- It must **download a file** immediately (not show a web page)
- File size about **73 MB** (MSI) or **64 MB** (EXE)
- File name must end with `.msi` or `.exe`

Release page: https://github.com/Bikash20018/DigitalHSS-Desktop/releases/tag/v4.17.0
