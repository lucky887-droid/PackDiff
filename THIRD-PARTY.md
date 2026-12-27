# Third-party components

The MIT license covers PackDiff. The following Java libraries are distributed unmodified under the [Apache License 2.0](docs/third-party/Apache-2.0.txt).

| Component | Version | Use |
| --- | --- | --- |
| [FlatLaf](https://github.com/JFormDesigner/FlatLaf) | 3.8 | Swing look and feel |
| [Gson](https://github.com/google/gson) | 2.15.0 | JSON reading and writing |
| [Error Prone annotations](https://github.com/google/error-prone) | 2.50.0 | Gson dependency |
| [Tomlj](https://github.com/tomlj/tomlj) | 2.2.0 | TOML parsing |

Tomlj 2.2.0 embeds a relocated copy of the [ANTLR 4.13.2 runtime](https://github.com/antlr/antlr4/blob/4.13.2/LICENSE.txt). Copyright (c) 2012-2022 The ANTLR Project. All rights reserved. The [complete BSD 3-Clause notice](docs/third-party/ANTLR-4.13.2.txt) accompanies both binary distributions. Retain it with redistributed copies.

The source repository includes Gradle wrapper files from [Gradle](https://github.com/gradle/gradle), also under Apache 2.0. JUnit runs only during development.

The portable build includes selected Eclipse Temurin OpenJDK 21.0.13.1+2-LTS Windows x64 modules. Retain `runtime/legal`, `runtime/NOTICE`, `runtime/temurin.json`, `runtime/build-jdk-release.txt` and `runtime/release`. See the [source delivery procedure](docs/RUNTIME.md) for the GPLv2 and Classpath Exception materials, the matching JDK source and the separate build script archive. These accompany the Windows ZIP in the staging directory. The Java distribution contains no runtime.

PackDiff has no affiliation with Mojang, Microsoft or any mod loader project. No Minecraft code, mods, brand artwork or game data are bundled.
