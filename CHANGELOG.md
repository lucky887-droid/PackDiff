# Changelog

## 1.0.2 — initial public release

- Compare unpacked Minecraft packs offline in the desktop app or from the command line. Java 21 is required.
- Cancel a queued or active scan and compare again immediately. Closing the window during export now waits for the report to finish before allowing another close attempt.
- Preserve literal escaped Forge version markers. Ignore unrelated names in Mods only and count all directory entries against one limit per side.
- The initial release includes source and the Java distribution. The optional Windows runtime image stays local.

## 1.0.1 — internal preview

- Stop ambiguous comparisons and offer explicit matching scopes on desktop and CLI.
- Resolve bounded TOML file properties, warn on unknown versions and reject malformed identities.
- Explain physical inventory and flag JARs that Fabric Loader 0.20.1 skips.
- Search user-facing values, keep large sorts and filtering off the event thread and export immutable snapshots asynchronously.
- Include the ANTLR notice, distribution documentation, verified Windows runtime provenance and staged source inputs.
- Normalize Windows archive metadata and verify extracted launchers, fingerprints, links and notices in the packaging process.

## 1.0.0 — internal preview

- Compare unpacked Minecraft instances and standalone mod folders.
- Read Fabric, Quilt, NeoForge and Forge metadata without starting the game.
- Inspect version changes, same-version rebuilds, renames, config edits and scripts.
- Search, filter and inspect results in a desktop app with a built-in sample.
- Generate Markdown and JSON reports with a command-line interface and optional change exit code.
- Include a Windows x64 portable build and a Java 21 distribution.
