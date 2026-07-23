; Inno Setup script for Digital HSS desktop (native JavaFX build).
; Wraps the jpackage app-image (../build/jpackage/Digital HSS) into a polished,
; branded Windows installer. Per-user install by default (no admin required).
;
; MICROSOFT STORE (Win32/EXE flow) — policy 10.2.9.2 "must install silently":
; the Store runs this exe with ONLY the switches typed into Partner Center ->
; Packages -> "Installer parameters". Inno Setup is interactive by default, so
; that field MUST contain:
;
;   /VERYSILENT /SUPPRESSMSGBOXES /NORESTART /CURRENTUSER
;
; What keeps silent mode UI-free (do not remove):
;   - the [Run] launch entry carries `skipifsilent` (no app auto-launch)
;   - PrivilegesRequired=lowest -> no UAC prompt; /CURRENTUSER pins the install
;     mode so the PrivilegesRequiredOverridesAllowed dialog can never appear
;   - no [Code] section -> no custom pages or prompts
; Full checklist: packaging/STORE-SUBMISSION.md

#define MyAppName "Digital HSS"
#define MyAppVersion "4.16.3"
#define MyAppPublisher "Haraiya Secondary School"
#define MyAppURL "https://play.google.com/store/apps/details?id=com.bikash.digitalhss"
#define MyAppExeName "Digital HSS.exe"
#define AppImage "..\build\jpackage\Digital HSS"

[Setup]
AppId={{8F3D2A41-7C6B-4E1A-9D55-1A2B3C4D5E6F}
AppName={#MyAppName}
AppVersion={#MyAppVersion}
AppVerName={#MyAppName} {#MyAppVersion}
AppPublisher={#MyAppPublisher}
AppPublisherURL={#MyAppURL}
AppSupportURL={#MyAppURL}
AppUpdatesURL={#MyAppURL}
VersionInfoVersion={#MyAppVersion}
VersionInfoCompany={#MyAppPublisher}
VersionInfoDescription={#MyAppName} Setup

; Per-user install so students can install without an administrator; the user can
; still switch to a machine-wide install in the dialog.
PrivilegesRequired=lowest
PrivilegesRequiredOverridesAllowed=dialog commandline
DefaultDirName={autopf}\{#MyAppName}
DefaultGroupName={#MyAppName}
DisableProgramGroupPage=yes
AllowNoIcons=yes

; Branding & look
WizardStyle=modern
SetupIconFile=icon.ico
UninstallDisplayIcon={app}\{#MyAppExeName}
WizardImageFile=wizard-large.bmp,wizard-large@2x.bmp
WizardSmallImageFile=wizard-small.bmp,wizard-small@2x.bmp
WizardImageStretch=yes

; Output
OutputDir=..\release
OutputBaseFilename=DigitalHSS-Setup-{#MyAppVersion}
Compression=lzma2/max
SolidCompression=yes

; 64-bit app image
ArchitecturesAllowed=x64compatible
ArchitecturesInstallIn64BitMode=x64compatible

[Languages]
Name: "english"; MessagesFile: "compiler:Default.isl"

[Tasks]
Name: "desktopicon"; Description: "{cm:CreateDesktopIcon}"; GroupDescription: "{cm:AdditionalIcons}"

[Files]
Source: "{#AppImage}\*"; DestDir: "{app}"; Flags: recursesubdirs createallsubdirs ignoreversion

[Icons]
Name: "{group}\{#MyAppName}"; Filename: "{app}\{#MyAppExeName}"; IconFilename: "{app}\{#MyAppExeName}"
Name: "{group}\Uninstall {#MyAppName}"; Filename: "{uninstallexe}"
Name: "{autodesktop}\{#MyAppName}"; Filename: "{app}\{#MyAppExeName}"; IconFilename: "{app}\{#MyAppExeName}"; Tasks: desktopicon

[Run]
Filename: "{app}\{#MyAppExeName}"; Description: "{cm:LaunchProgram,{#MyAppName}}"; Flags: nowait postinstall skipifsilent
