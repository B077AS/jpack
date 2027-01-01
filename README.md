<h1 align="center">
  <img src=".github/icon.png" alt="jpack logo" width="96"><br>
  jpack
</h1>

<h3 align="center">
  Updates for Java desktop apps, Java runtime included.<br>
  No store. No admin rights. No Java on the machine.
</h3>

<p align="center">
  A small native program, the <i>stub</i>, starts your app, downloads only what changed,<br>
  and swaps it in while <b>nothing is running</b>.
</p>

<p align="center">
  jpack is short for <b>jolt-pack</b>: born to ship <a href="https://github.com/B077AS/jolt">Jolt</a> apps, made for anything on the JVM: JavaFX, Swing, you name it.
</p>

<p align="center">
  <a href="https://central.sonatype.com/artifact/io.github.b077as/jpack-maven-plugin"><img alt="Maven Central" src="https://img.shields.io/maven-central/v/io.github.b077as/jpack-maven-plugin?label=Maven%20Central&color=C71A36"></a>
  <img alt="Java 17+" src="https://img.shields.io/badge/Java-17%2B-orange?logo=openjdk&logoColor=white">
  <img alt="Stub written in Rust, no JNI" src="https://img.shields.io/badge/stub-Rust%2C%20no%20JNI-5382A1">
  <img alt="Windows | Linux" src="https://img.shields.io/badge/Windows%20%7C%20Linux-x64-4CAF50">
  <img alt="License: Apache 2.0" src="https://img.shields.io/badge/License-Apache%202.0-blue">
  <img alt="Status: early" src="https://img.shields.io/badge/status-early-E8A200">
</p>

---

```xml
<configuration>
  <mainClass>my.app.Main</mainClass>
  <updateUrl>https://github.com/owner/repo/releases/latest/download</updateUrl>
</configuration>
```

That is all the configuration a plain app needs. `mvn package` builds it with its own Java runtime, and once you attach the release
files to a GitHub release, installed copies update themselves. The app contains no update code.

## Why jpack

- **Updates everything.** Your jars, the Java runtime, native libraries, assets, the launcher, and the updater itself.
- **Small downloads.** Only the parts that changed are fetched: a new jar costs the jar. An AppImage fetches only its changed blocks.
- **Never half updated.** A release is downloaded and verified first, swapped in with renames, and rolled back if it cannot start.
- **No server to run.** A release is a folder of static files. A GitHub release is enough.
- **Your UI, or none.** Update silently, from a launcher, or with a "Restart to update" button in the app.

| | jpack | jpackage | install4j | Conveyor |
| --- | --- | --- | --- | --- |
| Updates installed apps | Yes | No | Yes | Yes |
| How an update arrives | The parts that changed, swapped in by the stub | – | A new installer, downloaded and run | MSIX, Sparkle or apt, by platform |
| Builds installers | No, wrap its install folder in one | Yes | Yes | Yes |
| macOS | No | Yes | Yes | Yes |
| Price | Free, Apache 2.0 | Free, part of the JDK | Commercial | Free for open source, paid otherwise |

If you need installers made for you or macOS, use one of the others. (jpack is not related to the JDK's `jpackage`.)

> **Status: early.** Tested on Windows x64 and, in containers, Ubuntu 22.04 x64. macOS is not supported. If something is rough,
> please open an issue.

## Quick start

**1. Add the plugin.**

```xml
<plugin>
  <groupId>io.github.b077as</groupId>
  <artifactId>jpack-maven-plugin</artifactId>
  <version>0.2.1</version>
  <executions>
    <execution>
      <goals><goal>package</goal></goals>
    </execution>
  </executions>
  <configuration>
    <mainClass>my.app.Main</mainClass>
    <updateUrl>https://github.com/owner/repo/releases/latest/download</updateUrl>
  </configuration>
</plugin>
```

**2. Build** with `mvn package`. Your app must be a runnable jar with its dependencies, or set `includeDependencies`.

```
target/jpack/
  image/windows-x64/   the install folder: MyApp.exe, jpack.json, runtime/, app/
  dist/                MyApp-1.0.0-windows-x64.zip   (or .tar.gz on Linux)
  release/             jpack-windows-x64.json + one file per part   <- upload all of these
```

**3. Hand out** the install folder in an installer, or the archive. Install it per user, so that it can update itself.

**4. Publish the next release** by uploading every file in `target/jpack/release/` to `updateUrl`. Installed copies pick it up.

To show progress or a "Restart to update" button, add the dependency-free [`jpack-api`](jpack-docs/pages/reference/java-api.md)
library.

## Documentation

Read it at [jolt.williamsolari.com/jpack/docs](https://jolt.williamsolari.com/jpack/docs), or here:

| | |
| --- | --- |
| **Start** | [Getting started](jpack-docs/pages/start/getting-started.md) · [Your first update](jpack-docs/pages/start/first-update.md) · [How it works](jpack-docs/pages/start/how-it-works.md) · [With Jolt](jpack-docs/pages/start/jolt.md) |
| **Update flows** | [Silent](jpack-docs/pages/flows/silent-updates.md) · [Launcher](jpack-docs/pages/flows/launcher.md) · [Inside the app](jpack-docs/pages/flows/in-app.md) |
| **Packaging** | [Runtime and Java](jpack-docs/pages/packaging/runtime.md) · [Extra parts](jpack-docs/pages/packaging/parts.md) · [Windows](jpack-docs/pages/packaging/windows.md) · [Linux and AppImage](jpack-docs/pages/packaging/linux.md) · [Bridge mode (MCP)](jpack-docs/pages/packaging/bridge.md) |
| **Publishing** | [Releases and hosting](jpack-docs/pages/publishing/releases.md) · [Safety and rollback](jpack-docs/pages/publishing/safety.md) |
| **Reference** | [All settings](jpack-docs/pages/reference/settings.md) · [Java API](jpack-docs/pages/reference/java-api.md) · [Environment variables](jpack-docs/pages/reference/environment.md) · [The manifest](jpack-docs/pages/reference/manifest.md) · [Troubleshooting](jpack-docs/pages/reference/troubleshooting.md) |

## Build jpack itself

Requirements: JDK 17+ and Maven 3.9+ for the Java side (the tests build runtimes with `jlink`), and [Rust](https://rustup.rs) to
build the stub.

```
./build-stub.ps1         # Windows;  or  sh build-stub.sh  on Linux. Puts the stub in stubs/<platform>/
mvn install              # library, plugin, end-to-end tests (they run the real stub)
cd stub && cargo test    # the stub's own tests
```

The plugin bundles whatever is in `stubs/<platform>/` at build time. Build the Linux stub on Linux with `sh build-stub.sh`, on Ubuntu
22.04 or another system with an equally old glibc: the stub runs on the glibc version it was built against and on newer ones. With
`appimagetool` and the `file` command installed, the end-to-end tests also build and update a real AppImage.

| Module | What it is |
|---|---|
| `stub/` | The Rust stub |
| `jpack-api/` | The Java library (`io.github.b077as.jpack`) |
| `jpack-maven-plugin/` | The packager (`…jpack.build`, usable without Maven) and the `jpack:package` goal (`…jpack.maven`) |
| `jpack-tests/` | End-to-end tests: real releases, a local web server, the real stub, real runtimes |
| `jpack-docs/` | The documentation, one Markdown file per page, and the tests that check it (not published) |

`tools/MakeLogo.java` draws the logo: `java tools/MakeLogo.java .github/icon.png 256` (also `.svg` and `.ico`).

See the [changelog](CHANGELOG.md) for what each version added.

## License

[Apache License 2.0](LICENSE). The stub contains third-party Rust crates, all under permissive licenses; see
[THIRD-PARTY.md](THIRD-PARTY.md).
