# PackDiff

**Review candidate.** The audited 1.0.0 binaries are on hold. This revision needs independent re-audit and review of the [runtime source delivery process](docs/RUNTIME.md) before distribution.

**Compare two Minecraft modpack folders offline.** See which mods were added, removed, renamed or rebuilt, and which configuration files and scripts changed. Export a Markdown changelog for players or a JSON inventory for tooling.

![PackDiff showing two sample packs with eight differences](docs/sample.png)

## Try it

**Windows x64 portable build** — Extract the entire ZIP ending in `-windows-x64.zip`, then open `PackDiff.exe`. It includes Java. Keep the `app` and `runtime` folders beside the launcher. Builds are unsigned. Verify the ZIP checksum against a trusted copy before running it.

**Java 21 distribution** — Extract the smaller Java ZIP. With Java 21 available, run `bin/packdiff` on Linux or macOS, or `bin\packdiff.bat` on Windows.

**From this repository** — With a full JDK 21 and an internet connection for the first build, run `./gradlew run` on Linux or macOS, or `.\gradlew.bat run` in PowerShell. Gradle is included via its wrapper.

1. Click **Try sample** to explore a fictional pack without opening any files.
2. Choose the older folder under **Before** and the newer one under **After**. Drag and drop also works.
3. Click **Compare**. If Auto reports an ambiguous layout, choose **Mods only** for direct JARs or **Pack roots** for recognized child folders. Sort by column or search for a mod ID. Double-click a row to inspect paths, loader names and SHA-256 fingerprints.
4. Review any **Warnings**. **Export report** creates a new Markdown or JSON file. Exports cover the full comparison regardless of filters.

## What gets compared

| Input | Matching rule |
| --- | --- |
| Top-level JARs in `mods/` | Mod ID from Fabric, Quilt, NeoForge or Forge metadata. Unknown JARs use their filename. |
| `config/`, `defaultconfigs/` | Relative path and file contents, including subdirectories |
| `kubejs/`, `scripts/` | Relative path and file contents, including subdirectories |

Choose two unpacked instance roots or two standalone mod directories. Select the folder containing `mods`, which may be inside `.minecraft`. A direct mod directory limits the comparison to JARs. PackDiff does not download mods, resolve dependency conflicts, compare launcher settings or read saved worlds. Export archives such as `.mrpack` and CurseForge ZIPs need to be installed or unpacked into real instance folders first. A manifest alone is insufficient.

The inventory includes hidden files and mixed-case JAR extensions. It cannot determine actual loader activation. **Updated** means two known versions differ in either direction. **Repacked** means the bytes changed while the known version stayed the same. A changed hash alone says nothing about whether a file is trustworthy. See the [usage guide](docs/USAGE.md) and [security limits](SECURITY.md).

## Command line

From the extracted Windows portable folder, run in PowerShell

```powershell
.\packdiff-cli.exe "C:\Packs\Before" "C:\Packs\After" --output changes.md
.\packdiff-cli.exe "C:\Packs\Before" "C:\Packs\After" --json --check --output inventory.json
.\packdiff-cli.exe "C:\Packs\Before\mods" "C:\Packs\After\mods" --scope mods --check
```

With the Java distribution, use `bin/packdiff` or `bin\packdiff.bat` with the same arguments. Without `--output`, UTF-8 reports go to standard output. Exit code 2 indicates an error. With `--check`, 1 indicates differences and 0 indicates none. Warnings are separate from exit codes.

## Develop

```sh
./gradlew clean check installDist distZip
```

On Windows, use `.\gradlew.bat` in place of `./gradlew`. Follow the [Windows build instructions](docs/RUNTIME.md) for the runtime-inclusive ZIP and source archives. Build outputs go to `build/distributions/`. No signing credentials or GitHub token are needed.

New to Java? Start with `Comparison.java` under `src/main/java/io/packdiff`. Follow one row from `compare` through `Reports.write`. Then open `ScannerTest.java` to see how a tiny synthetic mod is built and compared. [Contributing](CONTRIBUTING.md) includes a code tour.

## License and credits

PackDiff is [MIT licensed](LICENSE). See [third-party notices](THIRD-PARTY.md) for library and runtime terms. The initial implementation, tests and documentation were developed with OpenAI Codex. This is an independent community utility.
