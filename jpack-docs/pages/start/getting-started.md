---
title: Getting started
group: Start
position: 110
description: Add the Maven plugin, build your app with its own Java runtime, and publish a release that installed copies pick up by themselves.
updated: 2027-01-01
---

jpack has three pieces. A **Maven plugin** builds the install folder of your app and the files its updates are served from. A small
native program, the **stub**, sits next to the installed app, starts it and updates it. A **Java library**, which is optional, lets
the app show what is going on.

<a id="requirements"></a>

## What you need

- JDK 17 or newer and Maven 3.9 or newer on the machine that builds.
- Your app as a runnable jar with its dependencies (a shaded jar), or set `includeDependencies` to copy the project's runtime
  dependencies next to it.
- Somewhere to put files that can be fetched over HTTPS. A GitHub release is enough.

Your users need nothing: no Java, no admin rights, no store. The plugin carries the stubs for Windows x64 and Linux x64 inside its
jar, so you do not need Rust.

<a id="plugin"></a>

## 1. Add the plugin

```xml pom.xml
<plugin>
  <groupId>io.github.b077as</groupId>
  <artifactId>jpack-maven-plugin</artifactId>
  <version>{{version}}</version>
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

Everything else has a default. [All settings](../reference/settings.md) lists what can be changed, in the pom or in
`src/jpack/jpack.json`.

<a id="build"></a>

## 2. Build

```bash
mvn package
```

```text
target/jpack/
  image/windows-x64/   the install folder: MyApp.exe, jpack.json, runtime/, app/
  dist/                MyApp-1.0.0-windows-x64.zip   (or .tar.gz on Linux)
  release/             jpack-windows-x64.json + one file per part   <- upload all of these
```

The build is for the machine it runs on. Build on Windows for Windows and on Linux for Linux.

<a id="hand-out"></a>

## 3. Hand it out

Wrap `image/<platform>/` in an installer (Inno Setup, WiX, a `.deb`), or hand out the archive from `dist/`. On Linux you can also
hand out [an AppImage](../packaging/linux.md#appimage). Install it **per user**: updates are written next to the app, so the user
has to be able to write there.

<a id="publish"></a>

## 4. Publish the next release

Raise the version, build, and upload **every file in `target/jpack/release/`** to the address in `updateUrl` (for GitHub: attach
them to a release). Installed copies pick it up on their next check.

<a id="next"></a>

## Where to go next

- [Your first update](first-update.md): see one happen on your own machine in a few minutes.
- Choose how updates feel: [silent](../flows/silent-updates.md), with [a launcher](../flows/launcher.md), or
  [inside the app](../flows/in-app.md).
- [How it works](how-it-works.md), if you want to know what happens on your users' machines.
