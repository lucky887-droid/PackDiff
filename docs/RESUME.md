# PackDiff recovery

This repository is the source of truth. Check `git status --short` and `git log -5 --oneline` first. Keep any uncommitted work. Each milestone is committed locally, with a Git bundle outside the repository. To recover from that bundle, run `git clone PackDiff.bundle PackDiff-restored`.

Use JDK 21 and the Gradle wrapper. Run `./gradlew clean test installDist` (Windows uses `.\gradlew.bat`). See the README for release commands once available.

## Milestones
- [x] Bootstrap build and recovery plan
- [x] Bounded, read-only folder comparison, reports and CLI
- [x] Desktop workflow, filters, export and demonstration
- [x] Regression tests, CI configuration, packaging, documentation and local release checks

## 1.0.0 handoff

The Windows portable image and Java distribution build with the script in `tools`. Run it from the repository root with JDK 21. Use generated fixtures only. This release was tested locally on Windows. Windows can require additional privileges for the symlink test. A junction was separately confirmed to be skipped. Non-ASCII command-line paths may require the UTF-8 folder list described in USAGE.md.

For the next release, check the hosted test matrix, review reports on a real instance with the owner's permission and confirm the runtime redistribution materials before distributing a portable ZIP. No hosted repository or credentials are needed to resume development.
