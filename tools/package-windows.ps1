# PowerShell 7, Windows x64, JDK 21, Python 3.10+ and tar.exe.
[CmdletBinding()]
param(
    [switch]$Offline,
    [switch]$Fetch,
    [string]$InputDirectory = 'runtime-inputs',
    [string]$Python = 'python'
)
$ErrorActionPreference = 'Stop'
Set-Location (Split-Path $PSScriptRoot -Parent)
if ($Fetch -and $Offline) { throw 'Choose either -Fetch or -Offline.' }
$pin = Get-Content -Raw tools/temurin.json | ConvertFrom-Json
$version = (Get-Content -Raw src/main/resources/packdiff.version).Trim()
if ($version -notmatch '^\d+\.\d+\.\d+$') { throw 'Expected a numeric release version.' }

function Confirm-TemurinInput([string]$name, [string]$expected) {
    $path = Join-Path $InputDirectory $name
    if ($Fetch -and !(Test-Path -LiteralPath $path)) {
        New-Item -ItemType Directory -Force -Path $InputDirectory | Out-Null
        $url = "$($pin.baseUrl)/$name"
        Invoke-WebRequest "$url.sha256.txt" -OutFile "$path.sha256.txt"
        $published = (Get-Content -LiteralPath "$path.sha256.txt" -Raw).Trim().Split(' ')[0]
        if ($published -ne $expected) { throw "Publisher checksum changed for $name" }
        Invoke-WebRequest $url -OutFile $path
    }
    if (!(Test-Path -LiteralPath $path -PathType Leaf)) { throw "Missing $name. See docs/RUNTIME.md." }
    if ((Get-FileHash -LiteralPath $path).Hash -ne $expected) { throw "Wrong SHA-256 for $name" }
    return (Resolve-Path -LiteralPath $path).Path
}

$binary = Confirm-TemurinInput $pin.binary $pin.binarySha256
$source = Confirm-TemurinInput $pin.source $pin.sourceSha256
$scripts = Join-Path $InputDirectory $pin.buildScripts
if ($Fetch -and !(Test-Path -LiteralPath $scripts)) {
    Invoke-WebRequest $pin.buildScriptsUrl -OutFile $scripts
}
if (!(Test-Path -LiteralPath $scripts) -or (Get-FileHash -LiteralPath $scripts).Hash -ne $pin.buildScriptsSha256) {
    throw 'Missing or changed Temurin build scripts. Review the pinned upstream revision.'
}
# Re-extract the verified toolchain for every build. Keep it outside Gradle's clean target.
$toolDir = Join-Path $InputDirectory ([guid]::NewGuid().ToString())
New-Item -ItemType Directory -Path $toolDir | Out-Null
tar.exe -xf $binary -C $toolDir
if ($LASTEXITCODE) { throw 'Cannot extract the pinned JDK.' }
$roots = @(Get-ChildItem -Directory -LiteralPath $toolDir)
if ($roots.Count -ne 1) { throw 'Unexpected JDK layout.' }
$jdk = $roots[0].FullName
$fields = @{}
foreach ($line in Get-Content -LiteralPath "$jdk/release") {
    if ($line -match '^([A-Z_]+)="(.*)"$') { $fields[$Matches[1]] = $Matches[2] }
}
$required = @{IMPLEMENTOR=$pin.vendor; JAVA_RUNTIME_VERSION=$pin.runtime; OS_ARCH=$pin.architecture;
    OS_NAME=$pin.platform; JVM_VARIANT=$pin.vm; SOURCE=$pin.sourceRevision; BUILD_SOURCE=$pin.buildRevision}
foreach ($key in $required.Keys) {
    if ($fields[$key] -cne $required[$key]) { throw "Unexpected Temurin $key" }
}

$previousJava = $env:JAVA_HOME
try {
    $env:JAVA_HOME = $jdk
    $flags = @('--console=plain', '--no-daemon', '-Dorg.gradle.java.installations.auto-detect=false',
        '-Dorg.gradle.java.installations.fromEnv=JAVA_HOME')
    if ($Offline) { $flags += '--offline' }
    & .\gradlew.bat @flags clean check installDist distZip
    if ($LASTEXITCODE) { throw 'Gradle build failed.' }
    New-Item -ItemType Directory -Path build/portable -Force | Out-Null
    & "$jdk/bin/jpackage.exe" --type app-image --name PackDiff --dest build/portable --input build/install/packdiff/lib `
        --main-jar "PackDiff-$version.jar" --main-class io.packdiff.Main --app-version $version `
        --vendor 'PackDiff contributors' --icon docs/packdiff.ico --java-options '-Xmx512m' `
        --add-modules java.desktop,java.sql,jdk.unsupported,jdk.charsets,jdk.localedata `
        --add-launcher 'packdiff-cli=tools/cli.properties'
    if ($LASTEXITCODE) { throw 'jpackage failed.' }
    $target = 'build/portable/PackDiff'
    Get-ChildItem build/install/packdiff | Where-Object { $_.Name -notin 'bin','lib' } |
        Copy-Item -Destination $target -Recurse
    Copy-Item "$jdk/NOTICE" "$target/runtime/NOTICE"
    Copy-Item "$jdk/release" "$target/runtime/build-jdk-release.txt"
    Copy-Item tools/temurin.json "$target/runtime/temurin.json"
    & .\gradlew.bat @flags windowsZip
    if ($LASTEXITCODE) { throw 'Windows archive failed.' }
    $dest = 'build/distributions'
    Copy-Item -LiteralPath $source -Destination $dest
    Copy-Item -LiteralPath $scripts -Destination $dest
    & $Python tools/verify_packages.py --windows
    if ($LASTEXITCODE) { throw 'Distribution checks failed.' }
    Get-ChildItem $dest -File | Where-Object { $_.Name -match '\.(zip|tar.gz)$' } | ForEach-Object {
        $hash = (Get-FileHash -LiteralPath $_.FullName).Hash.ToLowerInvariant()
        "$hash  $($_.Name)" | Set-Content -Encoding ascii -LiteralPath ($_.FullName + '.sha256')
    }
} finally {
    $env:JAVA_HOME = $previousJava
}
