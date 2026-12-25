param([string]$Python, [string]$ISCC="$env:LOCALAPPDATA\Programs\Inno Setup 6\ISCC.exe")
$ErrorActionPreference='Stop'
Set-Location (Split-Path $PSScriptRoot)
if (!$Python) { $Python='GovReader\.venv\Scripts\python.exe' }
$Python=(Resolve-Path $Python).Path
New-Item -Force -ItemType Directory build,release | Out-Null
& $Python -m PyInstaller --noconfirm --clean --windowed --onedir --log-level WARN `
    --name SealView --icon (Resolve-Path GovReader/SealView.ico).Path --specpath build --workpath build/work --distpath build/dist `
    --add-data '../GovReader/SealView.ico:.' --add-data '../GovReader/CCAIndia2022*.cer:.' `
    --add-data '../GovReader/issuers:issuers' --add-data '../GovReader/CCAIndia*.crl:.' --collect-all tkinterdnd2 --collect-data pyhanko `
    --collect-data pyhanko_certvalidator --collect-data tzdata --collect-all pypdfium2_raw `
    --hidden-import win32timezone --hidden-import PIL.ImageWin GovReader/reader.py
if ($LASTEXITCODE) { throw 'Application build failed' }
& $Python packaging/notices.py
if ($LASTEXITCODE) { throw 'License collection failed' }
if (!(Test-Path $ISCC)) { $ISCC="${env:ProgramFiles(x86)}\Inno Setup 6\ISCC.exe" }
& $ISCC /Qp packaging/SealView.iss
if ($LASTEXITCODE) { throw 'Installer build failed' }
