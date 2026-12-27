# Contributing to PackDiff

Start with a small reproducible example using fictional mods. Avoid real mod JARs, private configs, local usernames and player data. For security issues use [SECURITY.md](SECURITY.md).

## How a comparison works

Java files live under `src/main/java/io/packdiff/`.

1. `Main` starts the desktop interface without arguments. With two paths it runs the command-line workflow.
2. `PackScanner` visits selected folders, streams SHA-256 fingerprints and calls `ModMetadata` for JAR descriptors. Only this layer needs to read pack files.
3. `Comparison.Item` is a Java record. It groups the values for one mod, config or script. `Comparison.between` pairs records, then `compare` chooses a status using a sequence of conditions.
4. `Desktop` runs comparisons on a worker thread. `ResultsPanel` handles the table, search and detail dialogs. `Demo` supplies fictional records.
5. `Reports` takes the same comparison and creates Markdown or JSON.

For a first exercise, change the version of one fictional mod in `Demo.java`. Run the desktop sample and predict which status appears. Then compare your prediction with the conditions in `Comparison.java`.

## Local checks

Use JDK 21. Run `./gradlew clean check installDist` or `.\gradlew.bat clean check installDist` on Windows. Open `build/reports/tests/test/index.html` for test results. The link test is skipped on file systems without symlink privileges. CI requests Linux, Windows and macOS checks. Always exercise the real desktop on the target OS before publishing.

To regenerate the sample screenshot and Windows icon after `installDist`, use PowerShell from the repository root.

```powershell
javac -encoding UTF-8 -cp 'build/install/packdiff/lib/*' -d build/preview tools/Preview.java
java '-Djava.awt.headless=true' -cp 'build/preview;build/install/packdiff/lib/*' io.packdiff.Preview docs
```

## Dependency changes

Use explicit versions and review the upstream release and security advisories. When updating dependencies regenerate checksums with `./gradlew --write-verification-metadata sha256 clean check installDist`. Compare new checksums against independently obtained publisher values before committing. Verify the wrapper JAR and distribution against [Gradle's release checksums](https://gradle.org/release-checksums/). Review upstream source and pin GitHub Actions by full commit ID. Never disable verification to get a green build.

## Releases

Update the version in Gradle, the CLI help, the packaging script and documentation. Run the Windows packaging script and inspect both ZIPs, the accompanying SHA-256 files and third-party notices. Confirm the portable launcher works after extraction without a separate Java installation. Review the runtime redistribution terms and make matching runtime source available with any public portable release. CI saves build artifacts without publishing releases.
