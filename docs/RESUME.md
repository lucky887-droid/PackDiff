# PackDiff recovery

This repository is the source of truth. Check `git status --short` and `git log -5 --oneline` first. Keep any uncommitted work. Each milestone is committed locally, with a Git bundle outside the repository. To recover from that bundle, run `git clone PackDiff.bundle PackDiff-restored`.

Use JDK 21 and the Gradle wrapper. Run `./gradlew clean test installDist` (Windows uses `.\gradlew.bat`). See the README for release commands once available.

## Milestones
- [x] Bootstrap build and recovery plan
- [x] Bounded, read-only folder comparison, reports and CLI (compile once Desktop is present)
- [ ] Desktop workflow, filters, export and demonstration
- [ ] Regression tests, CI, packaging, documentation and release checks

Only use generated fixtures for tests. No uploading or publishing is needed. The goal is a local, GitHub-ready repository and a runnable Windows app.
