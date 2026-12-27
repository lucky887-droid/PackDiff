# Run from a clean checkout with a 64-bit JDK 21. Requires no installer or admin rights.
[CmdletBinding()]
param([switch]$Offline)
$ErrorActionPreference = 'Stop'
Set-Location (Split-Path $PSScriptRoot -Parent)
if (-not $env:JAVA_HOME) { throw 'Set JAVA_HOME to a full JDK 21.' }
$packager = Join-Path $env:JAVA_HOME 'bin/jpackage.exe'
if (-not (Test-Path -LiteralPath $packager)) { throw 'jpackage.exe is required.' }
$version = '1.0.0'
$gradleArgs = @('clean', 'check', 'installDist', 'distZip', '--console=plain')
if ($Offline) { $gradleArgs += '--offline' }
& .\gradlew.bat @gradleArgs
if ($LASTEXITCODE -ne 0) { throw 'Gradle build failed.' }
New-Item -ItemType Directory -Path build/portable -Force | Out-Null

& $packager --type app-image --name PackDiff --dest build/portable --input build/install/packdiff/lib `
    --main-jar "PackDiff-$version.jar" --main-class io.packdiff.Main --app-version $version `
    --vendor 'PackDiff contributors' --icon docs/packdiff.ico --java-options '-Xmx512m' `
    --add-modules java.desktop,java.sql,jdk.unsupported,jdk.charsets,jdk.localedata `
    --add-launcher 'packdiff-cli=tools/cli.properties'
if ($LASTEXITCODE -ne 0) { throw 'jpackage failed.' }
$target = 'build/portable/PackDiff'
Copy-Item -Path LICENSE,README.md,SECURITY.md,THIRD-PARTY.md,CHANGELOG.md -Destination $target
New-Item -ItemType Directory -Path "$target/docs/third-party" -Force | Out-Null
Copy-Item -Path docs/third-party/Apache-2.0.txt -Destination "$target/docs/third-party"
Copy-Item -Path docs/sample.png,docs/USAGE.md -Destination "$target/docs"
& "$target/packdiff-cli.exe" --help
if ($LASTEXITCODE -ne 0) { throw 'The packaged CLI failed its launch check.' }
$zip = "PackDiff-$version-windows-x64.zip"
# tar includes hidden runtime files, including jpackage's metadata.
tar.exe -a -cf "build/distributions/$zip" -C build/portable PackDiff
if ($LASTEXITCODE -ne 0) { throw 'Could not package the Windows image.' }
Get-ChildItem build/distributions -Filter *.zip | ForEach-Object {
    $hash = (Get-FileHash -LiteralPath $_.FullName -Algorithm SHA256).Hash.ToLowerInvariant()
    "$hash  $($_.Name)" | Set-Content -Encoding ascii -LiteralPath ($_.FullName + '.sha256')
}
