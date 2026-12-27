# PackDiff

**Compare two Minecraft modpack folders offline.** See which mods were added, removed, updated, renamed or rebuilt and which configs or scripts changed. Export a Markdown changelog for players or a JSON inventory for tools. PackDiff reads files without running mods or editing either pack.

![PackDiff showing two sample packs with eight differences](docs/sample.png)

## Get started

Install Java 21 and check that `java -version` works. Download the application ZIP named `packdiff-<version>.zip` from GitHub Releases. Extract the whole folder and keep `bin` and `lib` together. The application runs offline.

- **Windows** — Open `bin\packdiff.bat` or run `.\bin\packdiff.bat` in PowerShell.
- **Linux and macOS** — Open a terminal in the extracted folder and run `./bin/packdiff`. If the executable bit was lost during extraction, run `sh bin/packdiff`.

## Compare two packs

1. Click **Try sample** to explore a fictional pack, or start with your own folders.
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

From the extracted folder in PowerShell

```powershell
.\bin\packdiff.bat "C:\Packs\Before" "C:\Packs\After" --output changes.md
.\bin\packdiff.bat "C:\Packs\Before" "C:\Packs\After" --json --check --output inventory.json
.\bin\packdiff.bat "C:\Packs\Before\mods" "C:\Packs\After\mods" --scope mods --check
```

On Linux or macOS, use `./bin/packdiff` with the same arguments and local paths. Without `--output`, UTF-8 reports go to standard output. PackDiff refuses to overwrite reports. Exit code 2 indicates an error. With `--check`, 1 indicates differences and 0 indicates none. Review warnings even when the exit code is zero.

## Develop

Use JDK 21 and the included Gradle wrapper. The first build downloads Gradle and its dependencies. Run `./gradlew run` to launch from source or build the Java ZIP with

```sh
./gradlew clean check installDist distZip
```

On Windows, use `.\gradlew.bat` in place of `./gradlew`. ZIPs are written to `build/distributions/`. The [optional Windows runtime build](docs/RUNTIME.md) is for local testing only.

New to Java? Start with `Comparison.java` under `src/main/java/io/packdiff`. Follow one row from `compare` through `Reports.write`. Then open `ScannerTest.java` to see how a tiny synthetic mod is built and compared. [Contributing](CONTRIBUTING.md) includes a code tour.

## License and credits

PackDiff is [MIT licensed](LICENSE). See [third-party notices](THIRD-PARTY.md) for library and runtime terms. The initial implementation, tests and documentation were developed with OpenAI Codex. This is an independent community utility.
