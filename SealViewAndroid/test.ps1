param([string]$Tools="$env:TEMP\opencode\sealbuild",[string]$Python,[switch]$Live)
$ErrorActionPreference='Stop'
Set-Location $PSScriptRoot
$jdk=(Get-ChildItem "$Tools\jdk-17*" -Directory | Select-Object -First 1).FullName
$cp="$Tools\check;$Tools\pdfbox\classes.jar;$Tools\*;$Tools\android-35\android.jar"
if (!$Python) { $Python='..\GovReader\.venv\Scripts\python.exe' }
& $Python test\fixtures.py "$Tools\samples"
if ($LASTEXITCODE) {throw "Fixture generation failed"}
& "$jdk\bin\javac.exe" -encoding UTF-8 --release 8 -cp $cp -d "$Tools\check" src\Document.java src\SignatureCheck.java src\Appearance.java src\IssuerLists.java test\Smoke.java
if ($LASTEXITCODE) {throw "Compile failed"}
$options=@()
if ($Live) { $options+='live' }
& "$jdk\bin\java.exe" -cp $cp in.sealview.reader.Smoke "$Tools\samples" @options
if ($LASTEXITCODE) {throw "Smoke test failed"}
