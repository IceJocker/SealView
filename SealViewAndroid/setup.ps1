param([string]$Tools="$env:TEMP\opencode\sealbuild")
$ErrorActionPreference='Stop'
New-Item -Force -ItemType Directory $Tools,"$Tools\pdfbox" | Out-Null
function Fetch($name,$url,$hash) {
    $dest=Join-Path $Tools $name
    if (!(Test-Path $dest)) {
        curl.exe -fsSL --retry 2 $url -o $dest
        if ($LASTEXITCODE) {throw "Download failed: $name"}
    }
    if ((Get-FileHash $dest).Hash -ne $hash) { throw "Unexpected checksum: $name" }
}
Fetch 'platform.zip' 'https://dl.google.com/android/repository/platform-35_r02.zip' '0988CACAD01B38A18A47BAC14A0695F246BC76C1B06C0EEB8EB0DC825AB0C8E0'
Fetch 'tools.zip' 'https://dl.google.com/android/repository/build-tools_r35_windows.zip' '5753C679A1B90BCF6FBC9945A2CE39DFB9E74F1DF0831A1E1866AE5B594326F0'
if (!(Get-ChildItem $Tools -Filter 'jdk-17*' -Directory)) {
    Fetch 'jdk.zip' 'https://aka.ms/download-jdk/microsoft-jdk-17-windows-x64.zip' '364901796B376C427B4A0FF1CAEBC7ED37C0B055D6A1846B2E2258FC3B166683'
    tar -xf "$Tools\jdk.zip" -C $Tools
}
tar -xf "$Tools\platform.zip" -C $Tools
tar -xf "$Tools\tools.zip" -C $Tools
$maven='https://repo.maven.apache.org/maven2'
Fetch 'pdfbox\pdfbox.aar' "$maven/com/tom-roush/pdfbox-android/2.0.27.0/pdfbox-android-2.0.27.0.aar" '30277F879CFD571DB2A137582C95516A0D4EA6778E945519BC58CA93D57D88C7'
tar -xf "$Tools\pdfbox\pdfbox.aar" -C "$Tools\pdfbox"
$hashes=@{
    bcprov='0F1AE1E90ADBDF1804F53C5BD3B5E43085AE367C0BD82F1035911A810D9E796D'
    bcutil='103A4BD0665D328EAD3E52488F52E21A3AB01F0C0937C3C4FFDF8EEFB8C93DF3'
    bcpkix='C7DD4F507217399A0C7BB9737E4521077CE80A445F2752D83988AE08ECE9A91D'
}
foreach ($name in $hashes.Keys) {
    Fetch "$name.jar" "$maven/org/bouncycastle/$name-jdk15to18/1.87/$name-jdk15to18-1.87.jar" $hashes[$name]
}
if (Test-Path "$Tools\libs.zip") {Remove-Item "$Tools\libs.zip"}
