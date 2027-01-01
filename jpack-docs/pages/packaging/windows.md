---
title: Windows
group: Packaging
position: 330
description: Your name and icon on the programs in the task manager and taskbar, per-user installs, and what to hand out.
updated: 2027-01-01
---

<a id="branding"></a>

## Your name and icon

By default the plugin edits the Windows programs it ships so that nothing says "Java":

- the **stub** (`MyApp.exe`) gets your icon and file properties,
- the runtime gets a copy of `javaw.exe` named `MyApp.exe` with the same icon and properties, and every entry uses it, so the
  *running program* appears under your name in the task manager and taskbar.

```json src/jpack/jpack.json
{
  "branding": { "icon": "src/jpack/icon.ico", "description": "My App", "company": "Acme",
                "copyright": "© Acme", "product": "My App" }
}
```

Without an `icon`, `src/jpack/icon.ico` is used if it exists. Set `"brandJava": false` to leave the Java launcher as it is.

The edit is made in Java, with no external tool, and a signature that the edit would invalidate is removed. The stub is branded with
its own version and the Java launcher with the runtime's, never the app's, so these files stay the same between releases and are not
downloaded again.

<a id="install"></a>

## Installing

Install per user: updates are written next to the app, so no administrator rights are needed and none are asked for. An app in
Program Files cannot update itself.

Wrap `target/jpack/image/windows-x64/` in an installer such as Inno Setup or WiX, or hand out the zip from `dist/`.

<a id="console"></a>

## Console

The app runs with `javaw.exe`, without a console. `"console": true` starts it with `java.exe`, for command line programs. Fatal
problems of the stub show a message box instead of failing silently.
