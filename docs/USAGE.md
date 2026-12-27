# Using PackDiff

## Selecting the same scope on each side

Choose the directory containing the folders you want to compare. Minecraft can stay closed. For best results stop any launcher or synchronization job that is updating either pack.

```text
Meadow-1.4/              Meadow-1.5/
  mods/                    mods/
    example-1.jar            example-2.jar
  config/                  config/
    example.json             example.json
  saves/                 (ignored)
```

Choose the two Meadow folders to include configuration files. Choose both `mods` folders to compare only JARs. Both sides use the same scope. The CLI prints the selected scope on standard error. The desktop shows the selected mode above the folders.

| Desktop | CLI | Behavior |
| --- | --- | --- |
| Auto | `--scope auto` | Detect both inputs. Stop on mixed scopes, a top-level JAR beside a recognized directory, or a folder named mods containing recognized subdirectories. |
| Mods only | `--scope mods` | Read direct JARs in both selections and ignore all subdirectories. A folder named mods may be empty. Other standalone directories must have a JAR. |
| Pack roots | `--scope pack` | Read only supported child folders. Ignore root-level JARs such as a server launcher. Each side must contain at least one supported directory. |

For example, select **Mods only** when comparing two mods folders with their own config subfolders. Ambiguous Auto input returns CLI exit 2 before any report is created.

Mods only ignores subdirectories and unrelated file types. They still count toward the directory entry limit. During a scan you can click **Cancel** and immediately start a new comparison. Cancelled comparisons cannot be exported.

## Reading the table

| Status | Meaning |
| --- | --- |
| Added / Removed | Only present on the after / before side |
| Updated | The mod ID matches and the declared version strings differ. Includes downgrades. |
| Repacked | The mod ID and nonempty version match, but the SHA-256 fingerprints differ. ZIP timestamps alone can cause this. |
| Renamed | Same mod ID and identical bytes under a different filename |
| Changed | Same relative path with different bytes, or a matching mod ID with unknown version and different bytes |
| Unchanged | Matching entry with identical bytes and path |

**Modified** groups Updated, Repacked, Renamed and Changed. Search covers status, type, names, IDs, loaders, versions, file paths and hashes on both sides. Cells show version strings when available, filenames for renames and abbreviated hashes otherwise. With focus on the table, Alt+1 to Alt+5 sort by column. Press Enter to inspect full fingerprints. For changes in both known version and filename, the version takes priority. Above 500 rows searches wait for 150 ms of inactivity. Large sorts and filters run in the background and newer requests supersede earlier ones.

## How metadata is interpreted

Each JAR uses the first descriptor present in the following order. A combined JAR is counted once per declared mod ID, not once per supported loader.

1. `quilt.mod.json` → `quilt_loader` and its metadata
2. `fabric.mod.json` → top-level ID, name and version
3. `META-INF/neoforge.mods.toml` → all `[[mods]]` entries
4. `META-INF/mods.toml` → all `[[mods]]` entries

For TOML, `${file.jarVersion}` uses the manifest Implementation-Version. A placeholder such as `${file.release}` looks up a scalar in the top-level `[properties]` table. File-local keys can have up to 128 letters, digits, underscores or hyphens. At most 16 replacements and 256 characters per intermediate string are supported. Missing, cyclic, non-scalar or unsupported substitutions produce an unknown version and warning. With either version unknown, changed bytes produce Changed. Global launcher properties are unavailable offline.

An escaped placeholder such as `1.0-$${file.release}` is compared as the literal text `1.0-${file.release}`, even if the property changes. An inventory version such as `beta` remains visible. [Forge 1.20.x](https://github.com/MinecraftForge/MinecraftForge/blob/1.20.x/fmlloader/src/main/java/net/minecraftforge/fml/loading/moddiscovery/ModInfo.java) checks for a leading digit, so a version in this report may be rejected by the loader.

Fabric and Quilt identities require string IDs and versions. Their IDs start with a lowercase ASCII letter followed by 1–63 lowercase letters, digits, hyphens or underscores. Forge excludes hyphens. NeoForge also permits dotted segments beginning with lowercase letters. JSON keys in the inspected objects must be unique. This is partial identity validation. Earlier NeoForge releases may use Forge-style metadata. Loader labels describe descriptors and do not guarantee compatibility.

An unreadable, absent or unsupported descriptor produces a filename match and warning. If it changes filename too, expect a removal and addition. The same can happen when a mod changes its ID. Duplicate IDs on either side are paired by exact relative filename, with a warning.

This is a physical inventory of direct regular JARs, including dot-prefixed names, hidden files and uppercase extensions. PackDiff warns about those exceptions for Fabric descriptors because [Fabric Loader 0.20.1](https://github.com/FabricMC/fabric-loader/blob/0.20.1/src/main/java/net/fabricmc/loader/impl/discovery/DirectoryModCandidateFinder.java#L79-L93) skips them. It does not project that behavior onto other loaders. Nested mods, old `mcmod.info` metadata and disabled extensions are outside this release's scope.

## Reports

### Non-ASCII folder paths in the Windows CLI

Some Windows Java launchers convert command-line arguments through the system code page. If folder names contain characters outside that code page, use the desktop picker or create a UTF-8 file named `folders.txt` with two unquoted paths on separate lines, older first. Use a simple ASCII filename for the list and report. The folder list may include a UTF-8 BOM and is limited to 256 KiB. Relative paths resolve from your current working directory.

```powershell
@('C:\Packs\Before α', 'C:\Packs\After β') | Set-Content -Encoding utf8 folders.txt
.\bin\packdiff.bat --folders folders.txt --output changes.md
```

### Report contents

Markdown lists differences and warnings. JSON has two arrays, `changes` and `warnings`. Each change has a status and nullable `before` and `after` objects. Each object includes kind, ID, name, version, loader, relative filename and lowercase SHA-256. Missing text fields are empty. JSON includes unchanged items for auditing. Sort and search settings never change an export.

Save reports outside the scanned folders. An existing filename is always refused. Desktop export writes a snapshot in the background even if you change the selection. The window stays open if you try to close it during export. Wait for completion, then close it again. A failed write or forced process exit may leave an incomplete new file. Review reports before sharing them, including untrusted metadata, paths and warnings.
