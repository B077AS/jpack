---
title: Environment variables
group: Reference
position: 530
description: What the stub tells the programs it starts, and what you can tell the stub.
updated: 2027-01-01
---

<a id="set"></a>

## Set by the stub

| Variable | Value |
|---|---|
| `JPACK_HOME` | The install folder |
| `JPACK_EXE` | The file that starts the app again: the stub, or the AppImage. Use it for `myapp://` links and shortcuts |
| `JPACK_NAME`, `JPACK_VERSION` | The installed app's name and version |
| `JPACK_ENTRY` | The launch entry that was started |
| `JPACK_PORT`, `JPACK_TOKEN` | The channel to the stub, used by `Jpack.connect()` |
| `JPACK_BRIDGE`, `JPACK_BRIDGE_SOCKET` | With a [bridge](../packaging/bridge.md): its command word, and the socket the app listens on |

<a id="read"></a>

## Read by the stub

| Variable | Effect |
|---|---|
| `JPACK_DEBUG` | Also print the log to the console |
| `JPACK_NO_DIALOG` | Windows: show no message box on a fatal error |
| `JPACK_CHECK_DELAY_MS`, `JPACK_CHECK_INTERVAL_MS` | Timing of the `background` checks (default 5 s, then every `intervalHours`) |
| `JPACK_START` | Start this entry instead of the manifest's start entry |
| `JPACK_BRIDGE_TIMEOUT_MS` | How long a bridge waits for the app it started (default 60 s) |
