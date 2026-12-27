# Security policy

## Reporting

Use GitHub's private vulnerability reporting option under **Security** if the repository owner has enabled it. Otherwise open a minimal issue requesting a private contact method. Keep exploit details, modpacks, private paths, logs, tokens and personal data out of public issues. Include the application version and operating system when reporting privately. Fixes target the current release line.

## Trust boundary

PackDiff reads **user-selected local folders**. It never starts Minecraft, loads mod classes, runs scripts, extracts archives or contacts a mod service. There is no telemetry or updater. Gradle needs network access to obtain build tools and dependencies on a clean checkout. Desktop file pickers and the OS may access network locations if you choose them.

- Directory traversal skips symbolic links and Windows reparse points. Choose stable local folders under your control. Ancestors and concurrent filesystem replacements are outside this protection. A scan is not an atomic snapshot.
- The scanner reads recognized metadata through bounded streams. It checks ZIP central directory size before opening the JAR. Invalid metadata falls back to filename matching and a warning. It does not validate JAR signatures or establish file authenticity.
- Configs and scripts are streamed into SHA-256. Reports omit their contents and absolute root paths. Filenames, relative paths, metadata, digests and warnings can still be sensitive. Mod-supplied names are untrusted. Table cells disable Swing HTML rendering, and Markdown uses inline code spans.
- Export creates a new file only, at the selected destination. Save elsewhere to avoid adding a report to a future comparison.
- Resource limits reduce exposure to malformed inputs. They do not guarantee isolation from parser bugs, denial of service or malicious local processes. Use an isolated environment for hostile samples.

## Bounds per side

| Resource | Limit |
| --- | --- |
| Enumerated filesystem entries | 30,000 total across Auto scope detection and traversal |
| Resulting inventory items | 30,000 |
| Recursion below each supported directory | 24 levels |
| Relative filename | 1,024 UTF-16 code units, no control or format characters |
| JAR size / other file size | 512 MiB / 64 MiB |
| Total hashed bytes | 16 GiB |
| ZIP directory | 8 MiB, standard ZIP only |
| Individual descriptor or manifest | 256 KiB decompressed, 512 KiB compressed |
| JSON / TOML nesting | 64 |
| Declared TOML mods per file | 128 |
| File-local substitutions per version / intermediate characters | 16 / 256 |
| UTF-8 CLI folder list | 256 KiB |

Every entry returned by an enumerated directory counts, including excluded files and folders. Looking up the five fixed pack folder names is not a directory enumeration. Explicit modes skip the Auto enumeration. Mods only skips irrelevant files and directories before checking report names. Included or reported paths still undergo validation.

File, tree and total size violations abort comparison. Archive metadata restrictions produce a warning and filename fallback. Review warnings even when the exit code is zero.

Ambiguous Auto selections and mixed scopes abort before export. Only literal file-local scalar properties and the manifest version are resolved. No system properties, scripts or external URLs are evaluated. Unresolved versions are marked unknown. Physical inventory includes JARs that a loader may skip.

Portable builds pin the full Temurin archive, its source and the corresponding build script snapshot. The build checks all three SHA-256 values and compares packaged module notices against the pinned JDK. See [runtime release checks](docs/RUNTIME.md). The build workflow has no artifact publishing step.

## Build integrity

The wrapper distribution and Maven artifacts have pinned SHA-256 values. On updates, compare checksums with published values before trusting a new verification file. Workflows use commit-pinned actions, read-only repository permissions and no publishing credentials. Keep the bundled JDK patched and rebuild the portable package when updating it. The Windows launcher is unsigned. A checksum can detect changes only if your expected checksum comes from a trusted source.

Design references include [OWASP file processing limits](https://cheatsheetseries.owasp.org/cheatsheets/File_Upload_Cheat_Sheet.html), [Gradle dependency verification](https://docs.gradle.org/current/userguide/dependency_verification.html) and [GitHub Actions secure use](https://docs.github.com/en/actions/reference/security/secure-use).
