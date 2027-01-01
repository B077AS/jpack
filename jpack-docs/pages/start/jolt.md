---
title: Using it with Jolt
group: Start
position: 140
description: The places where jpack and Jolt meet - a launcher that is a Jolt window, a hand-over with no blank moment, and links that keep working.
updated: 2027-01-01
---

jpack is short for jolt-pack. It works with JavaFX, Swing or anything else on the JVM, but it was born to ship
[Jolt](https://jolt.williamsolari.com) apps.

A Jolt app needs one JVM flag, so put it in `jvmArgs` and users never see the warning:

```json src/jpack/jpack.json
{
  "mainClass": "com.example.notes.NotesApp",
  "updateUrl": "https://github.com/owner/repo/releases/latest/download",
  "jvmArgs": ["--enable-native-access=ALL-UNNAMED"],
  "branding": { "icon": "src/jpack/icon.ico", "description": "Notes", "company": "Acme" }
}
```

<a id="launcher"></a>

## A launcher that is a Jolt window

A [launcher](../flows/launcher.md) runs before the app: it checks, shows the download and hands over. A Jolt window with a page is
an easy way to draw "Downloading 42%". Every Jolt call is safe from any thread, so the progress callback can push straight to the
page.

```java
try (Jpack jpack = Jpack.connect()) {
    UpdateCheck update = jpack.check().get(30, TimeUnit.SECONDS);
    if (update.available()) {
        rpc.emit("status", "Downloading " + update.version());
        jpack.download((received, total) ->
                rpc.emit("progress", total == 0 ? 1.0 : (double) received / total)).get();
    }
    jpack.startAfterExit("app");      // the stub swaps the files in, then starts the app
}
app.quit();                           // the launcher must exit for the swap to happen
```

<a id="shown"></a>

## No blank moment at hand-over

The launcher can start the app while it is still on screen and close only when the app says its window is up. A Jolt app says so
right after it shows the window:

```java in the app
window.show();
if (Jpack.isAvailable()) {
    try (Jpack jpack = Jpack.connect()) {
        jpack.notifyShown();
    }
}
```

In a Spring Boot app, `JoltRuntime.whenShown()` completes once the window is on screen, which is the moment to call it.

<a id="restart"></a>

## Restart to update, in the page

```java
Jpack jpack = Jpack.connect();
jpack.onReady(version -> rpc.emit("update.ready", version));      // the page shows the button
jpack.check().thenAccept(u -> { if (u.available()) jpack.download(); });

rpc.on("update.restart", call -> {
    jpack.restartAfterExit();                                       // the stub starts the new version after the swap
    app.quit();
    return null;
});
```

<a id="links"></a>

## Links and autostart keep working

After an update the app's files change, but the stub stays where it is. `JPACK_EXE` is the one file that always starts the
installed app, so it is what `myapp://` links, autostart entries and shortcuts should point at.

```java
String exe = System.getenv("JPACK_EXE");        // null when started from the IDE
if (exe != null) {
    app.autostart().enable(List.of(exe, "--minimized"));
    app.urlSchemes().register("myapp", "My App", List.of(exe));
}
```

<a id="agents"></a>

## AI agents

Jolt apps get the app's side of [bridge mode](../packaging/bridge.md) from `jolt-mcp`, so an agent can use your installed app.
