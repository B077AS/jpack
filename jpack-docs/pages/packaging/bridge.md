---
title: Bridge mode (MCP)
group: Packaging
position: 350
description: Let a program that talks over standard input and output, such as an AI agent, reach your running app through the installed stub.
updated: 2027-01-01
---

Some programs talk to a tool by starting it and using its standard input and output: AI agents speaking the Model Context Protocol
work like this. A desktop app is already running, so the installed stub can be the pipe between the two.

```json src/jpack/jpack.json
{ "bridge": { "command": "mcp", "args": ["--agent-start"] } }
```

`MyApp.exe mcp` then connects its input and output to the app's socket. When nothing listens there it starts the app with `args`
(detached, so the app outlives the program that asked) and waits for the socket. No Java starts for the bridge itself.

<a id="app-side"></a>

## The app's side

- The app listens on the Unix domain socket named by `JPACK_BRIDGE_SOCKET`, which the stub sets for every program it starts from an
  install with a bridge. The path follows from the install folder.
- `Jpack.bridgeCommand()` gives the command to put in the other program's settings.
- To turn connections away, create `<socket>.off` next to it: the bridge then says so and starts nothing. Remove it when you listen
  again.
- `command` is a lowercase word of up to 32 letters, digits and `-`.
- The variables agent clients set for themselves (`CLAUDE*`, `ANTHROPIC_*`, `OPENAI_*`, `MCP_*`) are not passed to the app.

Jolt apps get the listening side from `jolt-mcp`.

<a id="mcp"></a>

## Open the app for a tool call only

An AI client starts every server it knows as soon as it starts, whether or not the session ever needs it. To keep that from opening
your app, say what goes over the bridge:

```json src/jpack/jpack.json
{ "bridge": { "command": "mcp", "args": ["--agent-start"], "protocol": "mcp" } }
```

While the app is closed the bridge then answers `initialize`, `ping` and `tools/list` itself, and only `tools/call` starts the app:
the handshake is repeated to it, then the call. When the app closes, the bridge stays and the next call starts it again.

The answers come from `<socket>.mcp`, which the app writes while it listens and leaves behind:

```json <socket>.mcp
{ "protocolVersions": ["2025-11-25"], "initialize": { "capabilities": {}, "serverInfo": {} }, "tools": { "tools": [] } }
```

`initialize` is the app's result without `protocolVersion` (the bridge picks the client's if listed, else the last one), and `tools`
is its `tools/list` result. Until the file exists the app is not started: the client is told to open it once. With Jolt, `jolt-mcp`
0.6.1 or later writes it.

> [!NOTE]
> A bridge that stays keeps the stub's file in use, so an installer of your own has to end `MyApp.exe mcp` processes before it
> replaces the files.
