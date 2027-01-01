---
title: Linux and AppImage
group: Packaging
position: 340
description: tar.gz installs update in place, and an AppImage updates by replacing its own file, fetching only the blocks that changed.
updated: 2027-01-01
---

Build on Linux. The stub has its own TLS and needs nothing beyond glibc 2.35 or newer.

<a id="tar"></a>

## The archive

`dist/` gets a `.tar.gz` of the install folder with its executable bits. Unpacked somewhere the user can write, it updates in place
like a Windows install.

<a id="appimage"></a>

## AppImage

With [`appimagetool`](https://github.com/AppImage/appimagetool) available (`$APPIMAGETOOL` or on the `PATH`), the plugin also
builds an AppImage of the install folder. The stub is its `AppRun`. `src/jpack/icon.png` is its icon.

An AppImage is one read-only file, so it updates by **replacing itself**:

1. The release publishes the AppImage and a small **block index** (about 0.1% of its size): a checksum per 16 KiB block.
2. The stub finds which blocks of the new file the installed one already has, at any position, and fetches the others with HTTP
   range requests.
3. The result is checked against the hash in the manifest and renamed over the old file. The running program keeps working from
   the old file until it exits; then the new AppImage starts the app.

Only the changed blocks cross the network, even when a changed jar shifts everything after it. Without a block index, the whole
file is fetched (resumably).

<a id="name"></a>

## A download link that never changes

The files are `MyApp-1.0.0-x86_64.AppImage` and the same name plus `.blocks`. Set `appImageName` (for example `MyApp.AppImage`) to
drop the version from both, so `releases/latest/download/MyApp.AppImage` is always the newest.

<a id="ci"></a>

## In GitHub Actions

`appimagetool` is needed only on the machine that builds, never on your users' machines. It is not bundled with the plugin. It is
itself an AppImage and the plugin runs it without FUSE, so downloading it and making it executable is all the setup.

```text .github/workflows/release.yml
- name: Get appimagetool
  run: |
    curl -fsSL -o appimagetool https://github.com/AppImage/appimagetool/releases/download/1.9.1/appimagetool-x86_64.AppImage
    echo "ed4ce84f0d9caff66f50bcca6ff6f35aae54ce8135408b3fa33abfc3cb384eb0  appimagetool" | sha256sum -c -
    chmod +x appimagetool
    echo "APPIMAGETOOL=$PWD/appimagetool" >> "$GITHUB_ENV"

- name: Build the release
  run: mvn -B package
```

If `appimagetool` is not found, the build still succeeds, only without the AppImage (a warning says so when `appImage` is `true`),
so check that the `.AppImage` is among the files you publish.

<a id="log"></a>

## The log

An AppImage cannot write next to itself, so its log is in `~/.local/state/jpack/`.
