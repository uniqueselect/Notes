# Unique Select Notes 2.1 — Release Notes

## Implemented in source

- Bumped Android version to 2.1 (versionCode 11).
- Removed duplicate inline action rows from selected note cards; long-press actions remain in the full-screen selection interface.
- Moved format choice/search out of the selection menu and into the dedicated export activity, with searchable format cards.
- Added a separate full-screen imported-file browser opened by long-pressing the Notes navigation icon. It indexes folder attachments and note attachments/images across Notes, Hidden, Archive and Trash, groups results by extension, and provides bottom search.
- Replaced the always-visible fast-scroll rails with a hidden, animated index control that opens on demand and switches between digits and A–Z.
- Reworked Horizontal display into a full-width Blogger-style feed instead of a two-column staggered grid.
- Reworked Icons display into adaptive file-manager tiles for notes and folders.
- Added timer action/expiry visibility to compact note/folder tiles; pinned note notifications already include timer type and expiry and are retained.
- Changed the bottom action dock to a fixed five-slot row without horizontal scrolling; shortened the delete label to fit narrow devices.
- Added explicit Default display mode.
- Made assigned-number ascending order the v2.1 default (with a one-time preference migration), added an explicit “Assigned number ↑” sort option, and improved numeric sorting to parse leading numeric values rather than requiring the entire title/name to be numeric.
- Optimized About Us logo assets from 3264px PNGs to transparent 1024px lossless WebP assets.
- Made Settings dialog use the app's themed surface and a bounded scrollable layout.

## Still requiring implementation or verification

- Full Blogger-grade WYSIWYG editor: the existing composer still uses marker-based rich text/Markdown/HTML behavior; a full visual document engine is not delivered in this source pass.
- 7z header encryption: the current 7z payload encryption remains; encrypted archive headers/file names are not implemented.
- Advanced 7z solid-block and compression-level controls are not implemented.
- Imported-file browser indexes files attached to notes/folders; it is not a separate persistent history of every arbitrary file previously selected/imported.
- Full localization beyond English is not implemented.
- Room migration, database ordering, pin persistence, image attachment, folder-cover and archive interoperability require runtime/device testing.
- APK build and install verification have not run in this environment because no Gradle executable/wrapper or Android SDK is installed.
