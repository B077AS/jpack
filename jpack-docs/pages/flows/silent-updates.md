---
title: Silent updates
group: Update flows
position: 210
description: With the background policy the stub looks for updates itself, and the app needs no update code at all.
updated: 2027-01-01
---

The app starts, the stub fetches a newer release in the background, and the next start is the new version. Nothing appears on
screen and your code knows nothing about it.

<a id="turn-on"></a>

## Turning it on

`background` is already the default when there is no launcher. All it needs is an `updateUrl`. With a launcher the default is
`manual`, so say it:

```json src/jpack/jpack.json
{
  "updateUrl": "https://github.com/owner/repo/releases/latest/download",
  "policy": "background",
  "intervalHours": 4
}
```

<a id="when"></a>

## When things happen

- **Looking:** five seconds after the app has started, then every `intervalHours` hours (default 4) while it stays open.
- **Downloading:** right away, when a newer release is published. Only the parts that changed.
- **Swapping:** when the app is closed. With several copies open, when the last one closes.

If the update address cannot be reached, nothing happens and the installed version keeps working. The stub tries again at the next
look.

Nothing is fetched when the install folder cannot be written to, for example when the app is installed for all users.

<a id="tell"></a>

## Telling the user, if you want to

The [Java library](../reference/java-api.md) also hears about the stub's own downloads, so a silent app can still say that a
version is waiting:

```java
if (Jpack.isAvailable()) {
    Jpack jpack = Jpack.connect();
    jpack.onReady(version -> showBadge("Version " + version + " will be used after a restart"));
}
```

For a button that restarts right away, see [Inside the app](in-app.md).
