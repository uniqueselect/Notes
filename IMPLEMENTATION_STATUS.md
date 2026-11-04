# Unique Select Notes 1.4 — implementation status

## Implemented in this incremental source update

- Application ID and Kotlin namespace changed to `com.unique.select.notes`; version code 4 / version name 1.4.
- Launcher label is `Notes`; added an adaptive vector launcher icon.
- Added Room migration 3→4 for `pinnedToTop` and included that state in JSON backup/restore.
- Notes and Folders are separate bottom-navigation destinations.
- Search field spans the full width; folder/new-folder, sort and count controls are below it.
- Search filters note title/body and folder name.
- Notes sorted by creation time by default; top-pinned notes are promoted above other notes.
- Pin action offers Pin to Top, Pin in Notification Bar, and both.
- Timestamp chips separate Created and Updated; 12-hour format is default, with 12/24-hour and time-zone selection.
- Full-screen note editor; lightweight Markdown insertion controls and Plain Mode.
- Selected notes can open the existing backup flow for normal or password-protected JSON export.
- Quick notification no longer has a Close action; Persistent Notification setting controls ongoing/swipe-dismiss behavior.
- Delete Requires Authentication preference is available for note deletion.
- About screen updated to v1.4 and GPL-3.0 wording.

## Partial / platform-dependent

- Notification inline title and description use two RemoteInput keys on one action. Android System UI/OEMs decide how inline reply fields and actions are rendered; the app cannot force all controls to appear in the collapsed notification shade.
- Persistent notifications use `setOngoing`; Android/OEM behavior, notification permission, DND and user channel settings still affect presentation.
- Folder page and sorting are functional at a basic level, but folder management/reordering and advanced folder sorting need further UI work.
- Rich text is currently Markdown-source editing, not a full WYSIWYG rich-text engine. Plain Mode does not strip Markdown; it simply hides the formatting toolbar.
- Bulk selected-note export currently passes selected IDs into the existing JSON backup flow. Additional formats and archive formats are not yet implemented.
- Timestamp formatting is configurable; time-zone picker uses the device's available Java time-zone IDs.

## Not yet implemented in this update

- Dedicated timer scheduling for individual and bulk notes/folders, with hide/delete execution and reboot rescheduling.
- Full 7z archive export/import (normal and protected), and additional export formats such as Markdown, TXT, HTML, CSV and PDF.
- Full WYSIWYG editor with formatting-preserving HTML/Spanned persistence and rich clipboard round-tripping.
- Reorderable management UI for pinned notes and folders.
- Complete folder-level pin-to-top/notification pin model and folder notification controls.
- Full multi-select operations for folders, encrypted-folder conversion and bulk encryption workflows.
- FAQ and language-selection screens.
- Share intents for individual and multiple notes/folders in all selected formats.
- Full authentication enforcement for every destructive path, including folder deletion and bulk folder deletion. The new setting currently gates the note-card delete path; this requires further security audit before production use.
- Search index and performance profiling with large note collections; no performance benchmark has been run.
- Full generated icon image included in density-specific launcher PNG assets.
- Canonical repository URL in About: not supplied yet, so it is intentionally not fabricated.

## Verification

- Kotlin compiler parser pass: no syntax diagnostics were found in the checked Kotlin sources. This is not an Android compilation.
- XML/YAML validation and ZIP integrity must be run before delivery.
- No Android SDK/Gradle build or physical-device tests have been run in this environment. GitHub Actions is the required build verification.
