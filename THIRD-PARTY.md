# Third-party components

The MIT license covers PackDiff. The following Java libraries are distributed unmodified under the [Apache License 2.0](docs/third-party/Apache-2.0.txt).

| Component | Version | Use |
| --- | --- | --- |
| [FlatLaf](https://github.com/JFormDesigner/FlatLaf) | 3.8 | Swing look and feel |
| [Gson](https://github.com/google/gson) | 2.15.0 | JSON reading and writing |
| [Error Prone annotations](https://github.com/google/error-prone) | 2.50.0 | Gson dependency |
| [Tomlj](https://github.com/tomlj/tomlj) | 2.2.0 | TOML parsing |

The source repository includes Gradle wrapper files from [Gradle](https://github.com/gradle/gradle), also under Apache 2.0. JUnit runs only during development.

The portable Windows build includes selected modules from Eclipse Temurin OpenJDK 21. See `runtime/legal` for the applicable GPLv2 with Classpath Exception and component notices. See `runtime/release` for the exact runtime version and [Adoptium releases](https://github.com/adoptium/temurin21-binaries/releases) for the corresponding source archive. Retain those notices with the runtime. The Java-only distribution contains no runtime.

PackDiff has no affiliation with Mojang, Microsoft or any mod loader project. No Minecraft code, mods, brand artwork or game data are bundled.
