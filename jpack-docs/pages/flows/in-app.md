---
title: Inside the app
group: Update flows
position: 230
description: The app downloads while the user works and offers a "Restart to update" button.
updated: 2027-01-01
---

No launcher: the app itself asks, downloads in the background and offers a restart. Add the library:

```xml pom.xml
<dependency>
  <groupId>io.github.b077as</groupId>
  <artifactId>jpack-api</artifactId>
  <version>{{version}}</version>
</dependency>
```

<a id="flow"></a>

## The whole flow

```java
if (Jpack.isAvailable()) {                       // false when started from the IDE
    Jpack jpack = Jpack.connect();
    jpack.onReady(version -> Platform.runLater(() -> showRestartButton(version)));
    jpack.check().thenAccept(update -> {
        if (update.available()) jpack.download();
    });
}
```

```java when the user clicks "Restart to update"
jpack.restartAfterExit();
System.exit(0);
```

The stub waits for the app to exit, swaps the new files in and starts the app again. If the user ignores the button, the new
version is used at the next start anyway.

<a id="manual"></a>

## Policy

Without a launcher the default policy is `background`, and the stub also downloads on its own, which `onReady` hears about too.
Set `"policy": "manual"` if nothing should be fetched unless your app asks.

<a id="cannot"></a>

## When an app cannot update

`canUpdate()` is `false` when there is no update address or the install folder cannot be written to. Hide your update controls
then.

Listeners and future callbacks run on the connection's own thread: hop to your UI thread before touching a window.
