[Setup]
AppId={{8EB1658F-B52B-49EF-941F-B432B817F36A}
AppName=SealView
AppVersion=1.1.0
AppPublisher=IceJocker
AppPublisherURL=https://github.com/IceJocker
AppSupportURL=https://github.com/IceJocker/SealView/issues
DefaultDirName={localappdata}\Programs\SealView
PrivilegesRequired=lowest
ArchitecturesAllowed=x64compatible
ArchitecturesInstallIn64BitMode=x64compatible
MinVersion=10.0
DisableProgramGroupPage=yes
UninstallDisplayIcon={app}\SealView.exe
SetupIconFile=..\GovReader\SealView.ico
ChangesAssociations=yes
WizardStyle=modern
Compression=lzma2
SolidCompression=yes
OutputDir=..\release
OutputBaseFilename=SealView-v1.1.0-Windows-x64-Setup

[Tasks]
Name: "desktopicon"; Description: "Create a desktop shortcut"
Name: "openwith"; Description: "Add SealView to Open with for PDF files"

[Files]
Source: "..\build\dist\SealView\*"; DestDir: "{app}"; Flags: ignoreversion recursesubdirs createallsubdirs

[Icons]
Name: "{userprograms}\SealView"; Filename: "{app}\SealView.exe"
Name: "{userdesktop}\SealView"; Filename: "{app}\SealView.exe"; Tasks: desktopicon

[Registry]
Root: HKCU; Subkey: "Software\Classes\Applications\SealView.exe"; ValueType: string; ValueName: "FriendlyAppName"; ValueData: "SealView"; Flags: uninsdeletekey; Tasks: openwith
Root: HKCU; Subkey: "Software\Classes\Applications\SealView.exe\SupportedTypes"; ValueType: string; ValueName: ".pdf"; ValueData: ""; Tasks: openwith
Root: HKCU; Subkey: "Software\Classes\Applications\SealView.exe\shell\open\command"; ValueType: string; ValueData: """{app}\SealView.exe"" ""%1"""; Tasks: openwith
Root: HKCU; Subkey: "Software\Classes\SealView.PDF"; ValueType: string; ValueData: "SealView PDF Document"; Flags: uninsdeletekey; Tasks: openwith
Root: HKCU; Subkey: "Software\Classes\SealView.PDF\Application"; ValueType: string; ValueName: "ApplicationName"; ValueData: "SealView"; Tasks: openwith
Root: HKCU; Subkey: "Software\Classes\SealView.PDF\DefaultIcon"; ValueType: string; ValueData: """{app}\SealView.exe"",0"; Tasks: openwith
Root: HKCU; Subkey: "Software\Classes\SealView.PDF\shell\open\command"; ValueType: string; ValueData: """{app}\SealView.exe"" ""%1"""; Tasks: openwith
Root: HKCU; Subkey: "Software\Classes\.pdf\OpenWithProgids"; ValueType: string; ValueName: "SealView.PDF"; ValueData: ""; Flags: uninsdeletevalue; Tasks: openwith

[Run]
Filename: "{app}\SealView.exe"; Description: "Launch SealView"; Flags: nowait postinstall skipifsilent
