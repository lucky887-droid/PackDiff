# PackDiff recovery

Check `git status --short` and `git log -8 --oneline` first. Keep any uncommitted work. The reviewed baseline is b2518e41c4f7ca56462e293cde37ff589fb8cc67. The original PackDiff.bundle predates the fixes. To restore the patched candidate from its own backup, run `git clone PackDiff-review.bundle PackDiff-restored` and `git -C PackDiff-restored fsck --full`. Compare HEAD to the development handoff.

Use JDK 21 and the Gradle wrapper. Run `./gradlew clean test installDist` (Windows uses `.\gradlew.bat`). See the README for release commands once available.

## Milestones
- [x] Bootstrap build and recovery plan
- [x] Bounded, read-only folder comparison, reports and CLI
- [x] Desktop workflow, filters, export and demonstration
- [x] Regression tests, CI configuration, packaging, documentation and local release checks

## Re-audit handoff

The local 1.0.1 candidate supersedes the held 1.0.0 downloads for testing only. Do not publish or upload it. Reproduce the scope fixture in ScopeTest, the descriptor cases in MetadataTest and the large desktop workload in tools/Benchmark.java. See CONTRIBUTING.md for the benchmark and docs/RUNTIME.md for the three verified packaging inputs. Test the extracted packages and repeat the build from a different directory. Keep synthetic fixtures outside the tracked tree.

Windows can require additional privileges for the symlink test. A junction was separately confirmed to be skipped. Non-ASCII command-line paths may require the UTF-8 folder list described in USAGE.md.

For the next release, check the hosted test matrix, review reports on a real instance with the owner's permission and confirm the runtime redistribution materials before distributing a portable ZIP. No hosted repository or credentials are needed to resume development.
