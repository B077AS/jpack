# The documentation of jpack

`pages/` is what [jolt.williamsolari.com/jpack/docs](https://jolt.williamsolari.com/jpack/docs) shows. The website reads it from this repository every 15 minutes, so a change is online soon after it is on `master`.

Each page is one Markdown file. It starts like this:

```
---
title: All settings
group: Reference
position: 510
description: One sentence for search engines and for the top of the page.
updated: 2027-01-01
---
```

- **The name of the file is its address:** `settings.md` is `/jpack/docs/settings`. Folders do not count. A renamed file breaks the links of other sites.
- `group` is the heading in the menu, and `position` the place in it. `updated` is the day of the last real change.
- Link to other pages by file, as on GitHub: `[Bridge mode](../packaging/bridge.md)`. A relative link to a `.md` file is taken as a docs page, so give anything else in the repository its full `https://` address.
- A line `<a id="name"></a>` above a heading gives it an address that stays when the heading changes.
- Name the file of an example after the language: ` ```xml pom.xml `.
- `> [!NOTE]` starts a note.
- `{{version}}` is the latest release.
- The only HTML that works is `<kbd>`, `<br>` and the `<a id>` above.

A new setting of the plugin or of `jpack.json` must get a row in `pages/reference/settings.md`: `SettingsDocsTest` fails otherwise.

This folder is a Maven module that is never published. Its tests check that every page has its header, that no link leads nowhere and that the settings page is complete:

```bash
mvn -pl jpack-docs -am test
```
