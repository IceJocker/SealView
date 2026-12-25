param([string]$Tools="$env:TEMP\opencode\sealbuild")
$ErrorActionPreference='Stop'
Set-Location $PSScriptRoot
$jdk=(Get-ChildItem "$Tools\jdk-17*" -Directory | Select-Object -First 1).FullName
$cp="$Tools\check;$Tools\pdfbox\classes.jar;$Tools\*;$Tools\android-35\android.jar"
& ..\GovReader\.venv\Scripts\python.exe test\fixtures.py "$Tools\samples"
if ($LASTEXITCODE) {throw "Fixture generation failed"}
& "$jdk\bin\javac.exe" -encoding UTF-8 --release 8 -cp $cp -d "$Tools\check" src\Document.java src\SignatureCheck.java src\Appearance.java src\IssuerLists.java test\Smoke.java
if ($LASTEXITCODE) {throw "Compile failed"}
& "$jdk\bin\java.exe" -cp $cp in.sealview.reader.Smoke "$Tools\samples"
if ($LASTEXITCODE) {throw "Smoke test failed"}
