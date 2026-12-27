# Windows runtime release gate

These instructions apply only to an optional Windows image for local development. The Java ZIP requires a separate Java installation and contains no JDK or JRE. Do not attach the runtime image to the initial GitHub release. The runtime source delivery and notice checks below are separate from publishing PackDiff source and the Java ZIP.

## Rebuild the portable app

Use Windows x64, PowerShell 7, Python 3.10 or newer, and the Windows tar utility. Run from the repository root. The Gradle wrapper is pinned to 9.9.4. The packaging script uses a fresh extraction of the pinned Temurin JDK for Gradle, compilation, linking, packaging and launch tests. The Windows payload is archived by Gradle in stable order with normalized timestamps. For repeatability, record the Windows build, PowerShell, Python and tar versions alongside the build results.

```powershell
.\tools\package-windows.ps1 -Fetch
```

The explicit fetch option downloads missing inputs from the official [Temurin 21.0.13.1+2 release](https://github.com/adoptium/temurin21-binaries/releases/tag/jdk-21.0.13.1%2B2) and checks the two published SHA-256 sidecars against tools/temurin.json. It also retrieves the build scripts at the exact revision in the JDK release metadata. The script snapshot hash was computed locally. GitHub may regenerate its archive, so investigate any difference before changing pins. All builds verify the three archive hashes, vendor, full version, platform, architecture, VM and source revisions before linking. The script leaves verified JDK extractions in the input directory for inspection. Keep that directory outside build and version control. For offline builds with a populated Gradle cache, supply all three files in runtime-inputs or pass an absolute directory with -InputDirectory. Supply -Python with the path to Python if needed.

```powershell
.\tools\package-windows.ps1 -Offline
```

| Input | SHA-256 |
| --- | --- |
| OpenJDK21U-jdk_x64_windows_hotspot_21.0.13.1_2.zip | bbebea1469996b276683c9299c227b294f85c847039c82633218186a4ad4fbf2 |
| OpenJDK21U-jdk-sources_21.0.13.1_2.tar.gz | 427e3eaec042f61c93258b5a42c86f3ddbad45a2ba95132dd4a3e3c07414bc8c |
| temurin-build-8d9fd6fa96e5066571a13823b07c2934e5958d8b.tar.gz | 0c9489a96b3c58c463327af7b33c147f2855da79a032ccad7aca2b9f377e5eea |

Inside the portable ZIP, runtime/temurin.json records exact input URLs and hashes, runtime/build-jdk-release.txt preserves upstream build metadata, runtime/release records linked modules, and runtime/NOTICE and runtime/legal retain vendor and module notices. SOURCE identifies revision 8799347eca78 and BUILD_SOURCE identifies 8d9fd6fa96e5066571a13823b07c2934e5958d8b. The application is separate from the runtime. No JDK sources have been edited.

## Before any public download

1. Independently inspect the [GPLv2 and Classpath Exception](https://openjdk.org/legal/gplv2+ce.html), especially GPLv2 section 3, and all applicable runtime notices. Confirm that the matching vendor source includes the complete sources and required scripts for these exact modules. Review the [Temurin build revision](https://github.com/adoptium/temurin-build/tree/8d9fd6fa96e5066571a13823b07c2934e5958d8b) and package any additional required build or installation scripts with notices. Keep the PackDiff packaging script available at the exact release commit. Get qualified review if completeness or applicable terms are uncertain.
2. Build twice from clean checkouts. Run tools/verify_packages.py --windows with JAVA_HOME pointing to the pinned full JDK. Check hashes, source and extracted payloads. Review the unsigned executables on target Windows systems.
3. After explicit authorization, offer the exact staged source tarball, any additional required materials and checksums alongside the corresponding binary at the same download location with equivalent access. Publish the source first. Check every link and download hash from a clean client. Maintain source access for as long as binaries are offered and retain release evidence. A vendor release-list link alone is insufficient for this process.
4. If correspondence or access cannot be established, withhold the Windows ZIP. The Java ZIP has no bundled JRE and requires a separate dependency-notice review. CI only verifies builds. It does not distribute them.
