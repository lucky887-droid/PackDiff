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

Choose the two Meadow folders to include configuration files. Choose both `mods` folders to compare only mods. If you mix scopes, configuration files on just one side appear added or removed. A folder named `mods` can be empty. Other standalone folders must contain a JAR. When a pack subdirectory is present, the pack-root interpretation takes precedence.

## Reading the table

| Status | Meaning |
| --- | --- |
| Added / Removed | Only present on the after / before side |
| Updated | The mod ID matches and the declared version strings differ. Includes downgrades. |
| Repacked | The mod ID and nonempty version match, but the SHA-256 fingerprints differ. ZIP timestamps alone can cause this. |
| Renamed | Same mod ID and identical bytes under a different filename |
| Changed | Same relative path with different bytes, or a matching mod ID with unknown version and different bytes |
| Unchanged | Matching entry with identical bytes and path |

**Modified** groups Updated, Repacked, Renamed and Changed. Search also matches file paths and hashes. Cells show version strings when available, filenames for renames and abbreviated hashes otherwise. Select a row and press Enter to inspect its full fingerprints. For changes in both version and filename, the version takes priority.

## How metadata is interpreted

Each JAR uses the first descriptor present in the following order. A combined JAR is counted once per declared mod ID, not once per supported loader.

1. `quilt.mod.json` → `quilt_loader` and its metadata
2. `fabric.mod.json` → top-level ID, name and version
3. `META-INF/neoforge.mods.toml` → all `[[mods]]` entries
4. `META-INF/mods.toml` → all `[[mods]]` entries

For TOML, the standard `${file.jarVersion}` placeholder uses the JAR manifest's Implementation-Version when present. Loader labels describe descriptors. Earlier NeoForge releases may use Forge-style metadata. PackDiff makes no Minecraft version or compatibility judgment.

An unreadable, absent or unsupported descriptor produces a filename match and warning. If it changes filename too, expect a removal and addition. The same can happen when a mod changes its ID. Duplicate IDs on either side are paired by exact relative filename, with a warning. Only active top-level `.jar` files are considered. Nested mods, old `mcmod.info` metadata and disabled extensions are outside this release's scope.

## Reports

### Non-ASCII folder paths in the Windows CLI

Some Windows Java launchers convert command-line arguments through the system code page. If folder names contain characters outside that code page, use the desktop picker or create a UTF-8 file named `folders.txt` with two unquoted paths on separate lines, older first. Use a simple ASCII filename for the list and report. The folder list may include a UTF-8 BOM and is limited to 256 KiB. Relative paths resolve from your current working directory.

```powershell
@('C:\Packs\Before α', 'C:\Packs\After β') | Set-Content -Encoding utf8 folders.txt
.\packdiff-cli.exe --folders folders.txt --output changes.md
```

### Report contents

Markdown lists differences and warnings. JSON has two arrays, `changes` and `warnings`. Each change has a status and nullable `before` and `after` objects. Each object includes kind, ID, name, version, loader, relative filename and lowercase SHA-256. Missing text fields are empty. JSON includes unchanged items for auditing. Sort and search settings never change an export.

Save reports outside the scanned folders. An existing filename is always refused. A failed write may leave an incomplete new file. Review reports before sharing them, including untrusted metadata, paths and warnings.
