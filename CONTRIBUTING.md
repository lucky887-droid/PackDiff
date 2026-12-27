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

Use JDK 21. Run `./gradlew clean check installDist distZip` or `.\gradlew.bat clean check installDist distZip` on Windows. Run `python3 tools/verify_packages.py` with Python 3.10+ to verify extracted Java packages and run fixture comparisons. Open `build/reports/tests/test/index.html` for test results. The file link test requires symlinks on Unix and can skip on Windows when permission is unavailable. CI requests Linux, Windows and macOS checks. Always exercise the real desktop on the target OS before publishing.

To regenerate the sample screenshot and Windows icon after `installDist`, use PowerShell from the repository root.

```powershell
javac -encoding UTF-8 -cp 'build/install/packdiff/lib/*' -d build/preview tools/Preview.java
java '-Djava.awt.headless=true' -cp 'build/preview;build/install/packdiff/lib/*' io.packdiff.Preview docs
```

## Dependency changes

Use explicit versions and review the upstream release and security advisories. When updating dependencies regenerate checksums with `./gradlew --write-verification-metadata sha256 clean check installDist`. Compare new checksums against independently obtained publisher values before committing. Verify the wrapper JAR and distribution against [Gradle's release checksums](https://gradle.org/release-checksums/). Review upstream source and pin GitHub Actions by full commit ID. Never disable verification to get a green build.

## Releases

Update `src/main/resources/packdiff.version` and record the change in the changelog. Gradle, both launch paths and the packaging script use that resource. Run the Java build and extracted-package check above. Generate a SHA-256 sidecar for the exact ZIP. Attach only that Java ZIP and sidecar to the initial release.

On pushes and pull requests, CI tests the Java distribution on three operating systems. Manual workflow runs also exercise the [optional Windows runtime build](docs/RUNTIME.md). The verifier runs comparisons, tests overwrite protection, verifies Markdown links and notices and, with --windows, launches the portable CLI without a system JDK on PATH. CI performs checks without uploading artifacts.

## Desktop performance probe

After installDist run these PowerShell commands with a fresh report filename. The synthetic 60,000-row benchmark prints microseconds spent in each event handler and wall time for sort and export. Compare repeated runs on the same host and JDK. These timings are diagnostics, not CI pass thresholds.

```powershell
javac -encoding UTF-8 -cp 'build/install/packdiff/lib/*' -d build/probe tools/Benchmark.java
java -Xmx512m '-Djava.awt.headless=true' -cp 'build/probe;build/install/packdiff/lib/*' io.packdiff.Benchmark build/probe.json
```
