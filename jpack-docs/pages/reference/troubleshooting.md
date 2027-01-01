---
title: Troubleshooting
group: Reference
position: 550
description: Where the log is, what the usual messages mean, and how to see more.
updated: 2027-01-01
---

<a id="log"></a>

## The log

The stub writes `jpack.log` next to itself, or in `~/.local/state/jpack/` for an AppImage. Set `JPACK_DEBUG=1` to also print it to
the console.

<a id="symptoms"></a>

## Symptoms

| Symptom | Likely cause |
|---|---|
| `…answered 404` | A file is missing at `updateUrl`. Upload every file in `target/jpack/release/`. |
| `…does not match the hash in the manifest` | The files at `updateUrl` are not from the same build as the manifest. Upload them together. |
| `the install folder cannot be written to` | The app is installed where the user cannot write, such as Program Files. Install it per user. |
| `no Java was found` | `systemJava` is on and the machine has no Java: set `JAVA_HOME` or put `java` on the `PATH`. |
| A class is missing only in the packaged app | `jdeps` cannot see modules loaded by reflection. Name them in [`addModules`](../packaging/runtime.md#modules). |
| No `.AppImage` in the release | `appimagetool` was not found, see [Linux and AppImage](../packaging/linux.md#appimage). |
| `unknown setting '…'` while building | A key in `jpack.json` that is misspelled, or a setting that only the pom takes, see [All settings](settings.md). |
| A new release is not offered again after it failed | It was rolled back. Publish a newer one, see [Trial and rollback](../publishing/safety.md#trial). |
| The old icon is still in the taskbar | Windows caches icons. Unpin and pin again, or restart Explorer. |
