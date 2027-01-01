---
title: Java API
group: Reference
position: 520
description: jpack-api lets an app or its launcher ask for updates, follow their progress and say what to start next.
updated: 2027-01-01
---

`jpack-api` has no dependencies and works from Java 17. It is optional: with the `background` policy an app needs no code at all.

```xml pom.xml
<dependency>
  <groupId>io.github.b077as</groupId>
  <artifactId>jpack-api</artifactId>
  <version>{{version}}</version>
</dependency>
```

```java
if (Jpack.isAvailable()) {          // started by a stub? false from an IDE
    Jpack jpack = Jpack.connect();
}
```

<a id="static"></a>

## Without a connection

| Method | Purpose |
|---|---|
| `Jpack.isAvailable()` | `true` when this program was started by a stub |
| `Jpack.connect()` | Connects to it. Throws `JpackException` when there is none or it does not answer |
| `Jpack.bridgeCommand()` | The command another program starts to talk to this app, see [Bridge mode](../packaging/bridge.md). Empty without one |

<a id="about"></a>

## About the installation

| Method | Purpose |
|---|---|
| `appName()`, `appVersion()` | What is installed and running |
| `entry()` | The launch entry this program was started as, such as `app` or `launcher` |
| `canUpdate()` | `false` when there is no update address or the install folder cannot be written to |
| `updatesInBackground()` | `true` with the `background` policy |
| `downloadedVersion()` | The version that is downloaded and waits for the next start, if any |

<a id="updating"></a>

## Updating

| Method | Purpose |
|---|---|
| `check()` | `CompletableFuture<UpdateCheck>`. Downloads nothing |
| `download()` | Downloads the newest release. Completes with its version, or empty when up to date |
| `download(listener)` | The same, reporting the progress of this download |
| `onProgress(listener)` | Progress of every download, including the stub's own. Returns a `Runnable` that stops listening |
| `onReady(listener)` | Called with the version when a release is downloaded and waits. Returns a `Runnable` that stops listening |

`UpdateCheck` is a record:

| Field | Meaning |
|---|---|
| `available()` | A release other than the installed one is published |
| `version()` | The published version, or the installed one when nothing is available |
| `downloadSize()` | Bytes a download would fetch: only the parts that changed |
| `downloaded()` | It is already downloaded and only waits for the app to exit |

A `ProgressListener` gets `progress(received, total)`, at most about ten times a second and once more at the end. `total` is 0 when
a release changes no files, only settings.

<a id="starting"></a>

## What starts next

| Method | Purpose |
|---|---|
| `startAfterExit(entry)` | What the stub starts once this program has exited, with a downloaded release swapped in first |
| `restartAfterExit()` | `startAfterExit` of this program's own entry |
| `cancelStartAfterExit()` | Takes either back |
| `startNow(entry)` | Starts the entry now, next to this program. Completes with its process id, or empty when an update waits: then it starts after this program exits |
| `whenShown(entry)` | Completes when that program has called `notifyShown()`, fails when it exits before that. Use it with a timeout |
| `notifyShown()` | This program's window is on screen |
| `close()` | Closes the connection. A running download goes on |

<a id="errors"></a>

## Errors and threads

Failures are `JpackException`s, with messages written to be shown or logged as they are, such as `…answered 404`.

Listeners and future callbacks run on the connection's own thread. Hop to your UI thread before touching a window:
`Platform.runLater` in JavaFX, `Application.dispatch` in Jolt, `SwingUtilities.invokeLater` in Swing.
