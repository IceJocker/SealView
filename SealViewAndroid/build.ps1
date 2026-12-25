param([string]$Tools="$env:TEMP\opencode\sealbuild")
$ErrorActionPreference='Stop'
Set-Location $PSScriptRoot
$jdk=(Get-ChildItem "$Tools\jdk-17*" -Directory | Select-Object -First 1).FullName
$bt="$Tools\android-15"
$sdk="$Tools\android-35\android.jar"
$out="$Tools\work"
function Run {
    $cmd=$args[0]
    $params=$args[1..($args.Count-1)]
    & $cmd @params
    if ($LASTEXITCODE -ne 0) {throw "$cmd failed: $LASTEXITCODE"}
}
if (Test-Path $out) {Remove-Item -Recurse -Force $out}
New-Item -ItemType Directory -Path $out,"$out\classes","$out\dex","$out\libdex" | Out-Null
Copy-Item -Recurse assets "$out\assets"
$libs=@("$Tools\pdfbox\classes.jar","$Tools\bcprov.jar","$Tools\bcpkix.jar","$Tools\bcutil.jar")
$java="$jdk\bin\java.exe"
Run "$bt\aapt2.exe" compile --dir res -o "$out\res.zip"
Run "$bt\aapt2.exe" link -I $sdk --manifest AndroidManifest.xml --java "$out\r" -A "$out\assets" -A "$Tools\pdfbox\assets" -o "$out\base.apk" "$out\res.zip"
$sources=(Get-ChildItem src\*.java).FullName
Run "$jdk\bin\javac.exe" -encoding UTF-8 --release 8 -cp (($libs+@($sdk)) -join ';') -d "$out\classes" "$out\r\in\sealview\reader\R.java" @sources
Run "$jdk\bin\jar.exe" cf "$out\app.jar" -C "$out\classes" .
$d8=@('-Xmx3G','-cp',"$bt\lib\d8.jar",'com.android.tools.r8.D8','--release','--min-api','26','--lib',$sdk)
if (!(Test-Path "$Tools\libs.zip")) {
    Run $java @d8 --output "$Tools\libs.zip" @libs
}
Run tar -xf "$Tools\libs.zip" -C "$out\libdex"
Run $java @d8 --classpath $libs[0] --classpath $libs[1] --classpath $libs[2] --classpath $libs[3] --output "$out\dex" "$out\app.jar"
$n=2
foreach ($dex in Get-ChildItem "$out\libdex\*.dex") {
    Copy-Item $dex.FullName "$out\dex\classes$n.dex"
    $n++
}
Run "$jdk\bin\jar.exe" uf "$out\base.apk" -C "$out\dex" .
Run "$bt\zipalign.exe" -f 4 "$out\base.apk" "$out\aligned.apk"

# Keep the update key outside the project; its random password is protected by Windows DPAPI.
$store="$env:LOCALAPPDATA\SealViewSigning"
New-Item -Force -ItemType Directory $store | Out-Null
$key="$store\sealview.p12"
$secret="$store\password.dpapi"
if (!(Test-Path $secret) -and !(Test-Path $key)) {
    $bytes=New-Object byte[] 32
    [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
    ConvertTo-SecureString ([Convert]::ToBase64String($bytes)) -AsPlainText -Force | ConvertFrom-SecureString | Set-Content $secret
}
$secure=Get-Content $secret | ConvertTo-SecureString
$env:SEALVIEW_STORE_PASS=([System.Net.NetworkCredential]::new('local',$secure)).Password
try {
    if (!(Test-Path $key)) {
        Run "$jdk\bin\keytool.exe" -genkeypair -keystore $key -storetype PKCS12 -alias sealview -keyalg RSA -keysize 3072 -validity 10000 -dname "CN=SealView Local Android" '-storepass:env' SEALVIEW_STORE_PASS
    }
    Run $java -jar "$bt\lib\apksigner.jar" sign --ks $key --ks-pass env:SEALVIEW_STORE_PASS --v4-signing-enabled false --out SealView.apk "$out\aligned.apk"
} finally {Remove-Item Env:SEALVIEW_STORE_PASS}
Run $java -jar "$bt\lib\apksigner.jar" verify --verbose SealView.apk
Get-Item SealView.apk | Select-Object FullName,Length
