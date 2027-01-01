---
title: Runtime and Java
group: Packaging
position: 310
description: jpack builds your app its own Java runtime with jlink. Choose its modules, bring your own, or use the Java on the machine.
updated: 2027-01-01
---

The plugin builds a Java runtime with `jlink` and ships it as the `runtime` part. The app and the launcher share it.

<a id="modules"></a>

## Which modules it gets

`jdeps` looks at the app's jars and the launcher's and takes what both need. It cannot see modules that are loaded by reflection:
if a class is missing only in the packaged app, name its module.

```json src/jpack/jpack.json
{
  "addModules": "jdk.crypto.ec,java.naming",
  "jlinkOptions": ["--strip-debug", "--no-man-pages", "--no-header-files", "--compress", "zip-6"]
}
```

`addModules` adds to what was detected. `modules` replaces the detection altogether. Both are lists separated by commas.

<a id="new-java"></a>

## A new Java version

A new Java version is just a new `runtime` part. Build with the newer JDK and publish: installed apps download that part and swap
it in with the app, also from a launcher that is itself still running on the old one.

<a id="other"></a>

## A runtime of your own

`runtime` names a ready runtime folder (a jlink image or a JRE) to ship instead of building one. `jmods` names the `jmods` folder
of another JDK, to build the runtime from that one, for example for another platform than the machine that builds.

<a id="system-java"></a>

## Using the machine's Java

With `"systemJava": true` no runtime is built or shipped. The release holds the jars and the stub, and every entry runs on the Java
installed on the machine: `JAVA_HOME/bin/java` when `JAVA_HOME` is set and has one, else the first `java` (Windows: `javaw.exe`, or
`java.exe` for a console entry) on the `PATH`.

Without one the stub logs `no Java was found` and exits with code 126. jpack does not check the Java version: the app or the
launcher should say so when it is too old. Branding the Java launcher does nothing here, since there is no runtime to brand.

This suits servers and tools whose machines have Java anyway. For desktop apps a shipped runtime is usually the better choice:
nothing to install, and the Java version is the one the app was tested with.
