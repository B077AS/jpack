---
title: How it works
group: Start
position: 130
description: Only one program ever starts your app, and it is not Java. What the stub does on each launch, and what is on the user's disk.
updated: 2027-01-01
---

The stub is a small native program next to your app, and it is the only thing that ever starts processes. While no Java process is
running, nothing is ever replaced under a live JVM: not the jars, not the runtime, not the launcher.

<a id="install-folder"></a>

## The install folder

```text
MyApp/
  MyApp.exe          the stub: the only program that starts processes
  jpack.json         what is installed (the manifest)
  runtime/           part: the Java runtime
  app/               part: your jars
  launcher/          part: your launcher (optional)
  update/            a downloaded release waiting to be swapped in (READY is written last)
  old/               what the last swap replaced; deleted once the new version has started
```

A release is a set of **parts**. Each is a folder here, published as a zip, and [the manifest](../reference/manifest.md) lists the
hash of each. A part whose hash did not change is not downloaded again.

<a id="launch"></a>

## One launch

1. The stub finishes any swap an earlier run left half done, then swaps in a downloaded release if one is waiting.
2. It starts the start entry from `jpack.json` (the app, or the launcher) on the installed runtime, and waits.
3. While the program runs, the stub serves its requests (check, download, progress) over a loopback channel, and with the
   `background` policy checks for updates itself.
4. When the program exits, the stub swaps in what was downloaded, then starts whatever the program asked for next.
5. A release that was just swapped in is on trial. If its first start fails before saying hello (and before running ten seconds),
   the old files are put back. Otherwise the replaced files are deleted.

<a id="swaps"></a>

## Swaps

New files are downloaded and unpacked next to the old ones, then switched in with folder renames, which take milliseconds whatever
their size. An interrupted swap (power cut, crash) is finished on the next start, so the app never runs with half old and half new
files. Any number of copies of the app can be open; files are swapped when the last one has closed.

The stub replaces itself like any other part: the running program is renamed aside and removed on the next start.

Arguments pass through: whatever the stub is started with, such as a file or a `myapp://invite/...` link, reaches the program it
starts.
