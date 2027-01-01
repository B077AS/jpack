---
title: All settings
group: Reference
position: 510
description: Every setting of the Maven plugin and of jpack.json, where each one can be written, and its default.
updated: 2027-01-01
---

Settings come from the **pom**, from **`src/jpack/jpack.json`** and from **defaults**, in that order: what the pom's
`<configuration>` says wins over the file. A project usually needs only `mainClass` and `updateUrl`.

The **Where** column says where a setting can be written:

- `pom`: an element in the plugin's `<configuration>`.
- `json`: a key in `jpack.json`. A key that is not one of these, or misspelled, is an error.
- `-D`: on the command line, as `-Djpack.<name>=…`. It counts only when the pom's `<configuration>` does not set it.

<a id="app"></a>

## The app

| Setting | Where | Default | Meaning |
|---|---|---|---|
| `name` | pom, json, -D | the project's name | The app's name as people see it |
| `version` | pom, json, -D | the project's version | The release's version |
| `executable` | pom, json, -D | name without spaces | File name of the stub, without `.exe` |
| `mainClass` | pom, json, -D | – | The class with `main` |
| `mainModule` | pom, json, -D | – | For a modular app: the jars go on the module path |
| `jvmArgs` | pom, json | – | JVM options. `${home}` stands for the install folder |
| `args` | pom, json | – | Arguments placed before the ones the user started the app with |
| `env` | pom, json | – | Environment variables for the program |
| `console` | pom, json, -D | `false` | Windows: start with a console (`java.exe`) |
| `jar` | pom, json, -D | the project's jar | The app's jar |
| `includeDependencies` | pom, json, -D | `false` | Copy runtime dependencies next to the jar and put them on the class path |
| `javaExecutable` | pom, -D | set by branding | Java program for every entry, relative to the install folder |

<a id="updates"></a>

## Updates

| Setting | Where | Default | Meaning |
|---|---|---|---|
| `updateUrl` | pom, json, -D | – | The folder the release files are served from. Without it the app never updates |
| `policy` | pom, json, -D | `manual` with a launcher, else `background` | `background` or `manual` |
| `intervalHours` | pom, json, -D | `4` | `background`: hours between two looks while the app stays open |
| `log` | pom, json, -D | `true` | `false`: the stub does not write `jpack.log`. A failure that stops the app is still logged. It applies from the release that says it |
| `includeStub` | pom, json, -D | `true` | Make the stub a part, so that releases can replace it |
| `rawParts` | pom, json, -D | – | [Parts published as a plain file](../packaging/parts.md#raw), not as a zip |

<a id="runtime"></a>

## Runtime

See [Runtime and Java](../packaging/runtime.md).

| Setting | Where | Default | Meaning |
|---|---|---|---|
| `modules` | pom, json, -D | detected with jdeps | Modules of the runtime, replacing the detection |
| `addModules` | pom, json, -D | – | Modules added to the detected ones |
| `jlinkOptions` | pom, json | – | Further options for `jlink` |
| `jmods` | pom, json, -D | this JDK | The `jmods` folder of the JDK to build the runtime from |
| `runtime` | pom, json, -D | built with jlink | A ready runtime folder to ship instead |
| `systemJava` | pom, json, -D | `false` | Ship no runtime: run on the Java of the machine |

<a id="launcher"></a>

## Launcher and start

| Setting | Where | Default | Meaning |
|---|---|---|---|
| `launcher` | pom, json | – | A program that runs before the app, see below |
| `start` | pom, json, -D | `launcher` when there is one, else `app` | The entry the stub starts unless `JPACK_START` names another |

`launcher` has:

- `jar` or `dependency` (`groupId:artifactId` of a dependency of the project): the launcher's self-contained jar.
- `mainClass`: needed.
- `jvmArgs`: its JVM options.
- `console`: Windows, run it with a console.

<a id="parts"></a>

## Extra parts

| Setting | Where | Default | Meaning |
|---|---|---|---|
| `parts` | pom, json | – | Folders that update on their own: `name` and `directory` |

Parts of the pom and of the file are both used. For the same name the pom wins.

<a id="windows"></a>

## Windows

| Setting | Where | Default | Meaning |
|---|---|---|---|
| `branding` | pom, json | – | `icon`, `description`, `company`, `copyright`, `product` |
| `brandJava` | pom, json, -D | `true` | Give the Java launcher the app's name and icon too |

<a id="linux"></a>

## Linux

| Setting | Where | Default | Meaning |
|---|---|---|---|
| `appImage` | pom, json, -D | `true` if `appimagetool` is found | Also build an AppImage |
| `appImageName` | pom, json, -D | `<executable>-<version>-<arch>.AppImage` | File name of the AppImage and of its block index |
| `appImageTool` | pom, -D | `$APPIMAGETOOL`, then the `PATH` | The `appimagetool` program |

<a id="bridge"></a>

## Bridge mode

| Setting | Where | Default | Meaning |
|---|---|---|---|
| `bridge` | json | – | `command`, `args` and `protocol`, see [Bridge mode](../packaging/bridge.md) |

<a id="build"></a>

## The build

| Setting | Where | Default | Meaning |
|---|---|---|---|
| `platform` | pom, -D | this machine, such as `windows-x64` | What to build for |
| `archive` | pom, json, -D | `true` | Also write the `.zip` or `.tar.gz` to `dist/` |
| `stub` | pom, -D | the one in the plugin | A stub program to use instead |
| `configFile` | pom, -D | `src/jpack/jpack.json` | The settings file |
| `outputDirectory` | pom, -D | `target/jpack` | Where `image/`, `release/` and `dist/` go |
| `skip` | pom, -D | `false` | Skip the goal |

<a id="file"></a>

## The settings file

```json src/jpack/jpack.json
{
  "name": "Komm",
  "mainClass": "komm.Launcher",
  "updateUrl": "https://github.com/owner/repo/releases/latest/download",

  "jvmArgs": ["-Xmx2g", "--enable-native-access=ALL-UNNAMED", "-Dapp.version=${project.version}", "-Dapp.home=${home}"],

  "branding": { "icon": "src/jpack/icon.ico", "description": "Komm", "company": "Komm" },

  "launcher": { "dependency": "my.group:my-launcher", "mainClass": "my.launcher.Main", "jvmArgs": ["-Xmx128m"] },

  "parts": [ { "name": "plugins", "directory": "src/plugins" } ]
}
```

- `${project.version}`, `${project.basedir}`, `${project.build.directory}`, the pom's properties and `-D` properties are replaced.
  Anything else, such as the stub's `${home}`, is left as written.
- Relative paths are relative to the project folder.
- `src/jpack/icon.ico` is the Windows icon and `src/jpack/icon.png` the AppImage's, without any setting.
