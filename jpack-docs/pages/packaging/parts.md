---
title: Extra parts
group: Packaging
position: 320
description: Ship plugins, assets or models as parts that update on their own, and publish jars as plain files.
updated: 2027-01-01
---

A release is a set of parts: `runtime`, `app`, `launcher` and `stub`, plus any folder of your own. Each is downloaded only when it
changed.

<a id="add"></a>

## A folder of your own

```json src/jpack/jpack.json
{
  "parts": [
    { "name": "plugins", "directory": "src/plugins" },
    { "name": "models",  "directory": "models" }
  ]
}
```

Each part becomes a folder of that name next to the stub. The app finds it under `JPACK_HOME`, and `${home}` stands for the same
folder in `jvmArgs`:

```java
Path plugins = Path.of(System.getenv("JPACK_HOME"), "plugins");
```

<a id="names"></a>

## Names

A part name is a folder in the install folder: letters, digits, `.`, `_` and `-`, at most 64, starting with a letter or a digit.
`update`, `old`, `trash`, `stub`, `system` and anything starting with `jpack` are refused, since jpack uses them itself.

<a id="reproducible"></a>

## Why unchanged parts are not downloaded

The zips are reproducible: the same files give the same bytes, so a part that did not change keeps its hash from one release to the
next. A file that differs on every build, such as a time stamp in a jar, makes its part download again.

<a id="raw"></a>

## Plain files instead of zips

`rawParts` publishes a part as the one file it consists of:

```json src/jpack/jpack.json
{ "rawParts": ["app", "launcher"] }
```

The release then lists `MyApp-1.0.0.jar` itself: nothing to unzip, and one copy serves every platform when the jar is built once.

> [!WARNING]
> This writes manifest format 2, which an older stub refuses. Bring installations with an older stub up to date with a release that
> still uses zips first.
