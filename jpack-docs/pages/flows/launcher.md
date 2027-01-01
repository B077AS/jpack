---
title: With a launcher
group: Update flows
position: 220
description: A small program that runs before your app, shows the download and hands over, all in the same launch.
updated: 2027-01-01
---

A launcher is a program that runs *before* the app: it checks, shows the download and hands over. It can be written with anything:
JavaFX, Swing, [Jolt](../start/jolt.md). The user sees the update happen and is on the new version in the same launch.

<a id="add"></a>

## Adding one

Give it as a self-contained (fat) jar, either by path or as a dependency of the project:

```xml pom.xml
<dependency>
  <groupId>my.group</groupId>
  <artifactId>my-launcher</artifactId>
  <version>1.0.0</version>
  <scope>provided</scope>   <!-- not on the app's own class path -->
</dependency>
```

```json src/jpack/jpack.json
{
  "launcher": {
    "dependency": "my.group:my-launcher",
    "mainClass": "my.launcher.Main",
    "jvmArgs": ["-XX:+UseSerialGC", "-Xmx128m"]
  }
}
```

With a launcher, the stub starts it first, and the app starts when the launcher asks. The two share one runtime and one version,
and both update with every release. The policy is `manual` unless you say otherwise.

<a id="update"></a>

## Check, download, hand over

```java
try (Jpack jpack = Jpack.connect()) {
    UpdateCheck update = jpack.check().get(30, TimeUnit.SECONDS);
    if (update.available()) {
        jpack.download((received, total) ->
                Platform.runLater(() -> bar.setProgress(total == 0 ? 1 : (double) received / total)))
             .get();
    }
    jpack.startAfterExit("app");      // the stub swaps the files in, then starts the app
}
Platform.exit();                        // the launcher must exit for the swap to happen
```

If the update server cannot be reached, skip the download and still call `startAfterExit("app")`: the installed version starts.

The stub looks at the update address as soon as it starts, while the launcher's Java is still starting, so the launcher's `check()`
usually answers at once.

<a id="stay"></a>

## Staying on screen until the app is up

With `startAfterExit`, nothing is on screen between the launcher closing and the app's window appearing. `startNow` starts the app
while the launcher is still open, and the launcher closes once the app says its window is up:

```java in the launcher
// after the check, and the download if there was one
if (jpack.startNow("app").get(30, TimeUnit.SECONDS).isPresent()) {
    try {
        jpack.whenShown("app").get(60, TimeUnit.SECONDS);
    } catch (ExecutionException e) {
        showError(e.getCause().getMessage());    // "'app' ended with exit code 1 before its window appeared."
        return;                                   // keep the launcher open, offer a retry (startNow again)
    } catch (TimeoutException e) {
        // the app never said so (an older app): close anyway
    }
} else {
    showStatus("Starting…");                     // an update was downloaded: it is swapped in once the launcher has exited
}
Platform.exit();
```

```java in the app
// once the window is visible
if (Jpack.isAvailable()) {
    jpack.notifyShown();
}
```

> [!NOTE]
> When an update was downloaded the launcher has to exit first, because files are only swapped while no Java program runs. Then
> `startNow` behaves like `startAfterExit` and completes empty: show something like "Starting…" before closing.

With a stub older than the library, `startNow` also falls back to `startAfterExit`, and `notifyShown` does nothing. The stub's
exit code is the app's.

<a id="command-line"></a>

## A launcher that is a command line tool

Set `"console": true` in `launcher` so that on Windows it runs with `java.exe`: started from a terminal, it prints into that
terminal and reads from it. Any entry can be started instead of the start entry by setting `JPACK_START=<entry>` for the stub.

<a id="server"></a>

## A server and its tool

Set `"start": "app"`, so the service (systemd, a Windows service wrapper, a container) starts the stub and gets the server, and
start the tool as `JPACK_START=launcher <stub> <arguments>`. The tool can check, download with its progress, stop the service and
exit: its stub swaps the files in once nothing runs.

The release stays on trial until the server's own first start. A run of another entry than the start entry never decides whether a
new release is healthy, so a `tool status` during the server's first seconds does not confirm it, and a server that fails at once
is still rolled back.
