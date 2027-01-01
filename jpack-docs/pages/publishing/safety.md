---
title: Safety and rollback
group: Publishing
position: 420
description: What the stub checks before it installs anything, and what happens when a release is bad.
updated: 2027-01-01
---

<a id="checks"></a>

## What is checked

| Rule | What it means |
|---|---|
| https only | The update address and every file address must be `https://`. Plain `http://` is accepted only for `localhost` and `127.0.0.1`, for testing. |
| Every part is verified | Checked against the SHA-256 in the manifest before it is unpacked. A mismatch discards the download. |
| Paths stay inside | A part name or a path that would land outside the install folder makes the part unusable. |
| Bounded input | The manifest is limited to 1 MB, the channel limits every line, and a download larger than the manifest says is refused. |
| The channel is local | The stub listens on `127.0.0.1` on a random port. Each program it starts gets its own one-time token, which stops working when the program exits. |

> [!NOTE]
> Releases are not signed: the hashes in the manifest are only as trustworthy as the place the manifest comes from. Keep write
> access to your release host as tight as your source code.

<a id="swaps"></a>

## A swap never half-happens

Nothing installed is touched until a release is complete and verified. A swap that cannot finish (a file held by an antivirus
scanner, say) is undone completely and tried again later. One that is interrupted is finished on the next start.

<a id="trial"></a>

## Trial and rollback

The previous version is kept until the new one has started, then deleted. A new version counts as started when it says hello over
the channel, exits with code 0, or runs for ten seconds.

A release that fails before that is rolled back and not offered again. To fix it, publish a newer release.

<a id="cut-off"></a>

## Cut-off downloads

HTTP range requests continue a download where it stopped, and failed attempts are retried.
