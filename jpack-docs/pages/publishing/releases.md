---
title: Releases and hosting
group: Publishing
position: 410
description: A release is a folder of static files, so any web server or a GitHub release can host it.
updated: 2027-01-01
---

A release is the folder `target/jpack/release/`: a manifest and one file per part. The stub fetches
`<updateUrl>/jpack-<platform>.json` and then the files named in it, using only `GET` and `Range`. No API, no server code.

<a id="github"></a>

## GitHub releases

```text updateUrl
https://github.com/<owner>/<repo>/releases/latest/download
```

Attach every file of `target/jpack/release/` to each release. **Upload all of them every time**, including parts that did not
change: a user who skips a version needs whichever parts changed since theirs.

Build one release per platform (`jpack-windows-x64.json`, `jpack-linux-x64.json`). Their files do not collide, so they can be
attached to the same release.

<a id="other"></a>

## Any other host

Put the files in one folder, on a web server or an object store, and point `updateUrl` at it. It has to be `https://`. When you
replace a release in place, upload the parts first and the manifest last.

<a id="rollback"></a>

## Going back

Releases are compared by content: version, parts and launch settings. The stub moves to whatever is published when it differs from
what is installed, so publishing an earlier release again rolls everyone back to it.

<a id="without"></a>

## Without an update address

A build without `updateUrl` never looks for updates. The plugin warns about it.
