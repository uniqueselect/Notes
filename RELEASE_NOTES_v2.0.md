# Unique Select Notes v2.0 — Working Release Notes

## Implemented in the 2.0 source pass
- Corrected appearance semantics: switch ON means Dark; OFF means Light. The appearance dialog now highlights the active mode and uses matching sun/moon icons.
- Added the supplied brand lockups to About Us: `c_w.png` for dark mode and `w_b.png` for light mode.
- Added guarded physical database filename migration from `inotify.db` to `unique.select.notes.db`. SQLite WAL is checkpointed before rename; if the operation cannot be completed safely, the app continues using the legacy file.
- Expanded image selection to use AndroidX Photo Picker plus an explicit Storage Access Framework `OpenDocument` fallback for notes and folder covers.
- Fixed attachment-only draft persistence so a note containing only an image or file is not discarded as an empty draft; added an instrumentation regression test.
- Refactored the editor into a scrollable Blogger-inspired Note composer with formatting actions, image/file controls and a larger writing area. Formatting remains Markdown/HTML marker insertion, not a complete WYSIWYG engine.
- Reworked Icons mode into Play Store-inspired full-width thumbnail rows with title, description, timestamps and status metadata.
- Reworked Horizontal mode into a two-column staggered grid inspired by Google Keep.
- Moved Filter before Pinned in the bottom action rail; labels are below icons and the rail scrolls horizontally with added spacing.
- Increased Add and selection-confirm icon sizes.
- Long-pressing notes, folders or folder files opens the full-screen selection/action surface. It includes searchable export-format cards for notes/folders; file selection offers share/remove actions. Back dismisses the surface and clears the selection.
- Added per-item selection highlighting and multi-selection check indicators. A single selection does not show the confirmation check icon.
- Consolidated note and folder pin state into three contextual actions: top, notification and both; each label changes to Unpin when applicable.
- Reworked pinned manager content to scroll and show a live item count.
- Removed the redundant “You made it behind the lock” empty-state copy; the protected-space banner remains the unlock indicator.
- Protected 7z exports now use the standard 7z container with native AES-256 content encryption and LZMA2 compression. One generic JSON payload entry keeps note/folder names within the encrypted data. The export UI describes the archive layout and limitations.
- Normal export choices remain JSON, TXT, Markdown, HTML, CSV, PDF and 7z. Text/document exports include original binary attachments in a standard ZIP bundle by default (with an opt-out for plain documents). Protected export is standardized to 7z for compatibility with archive managers.
- Updated CI artifact labels to v2.0 and added release APK signing-certificate reporting.
- Version updated to `2.0`, versionCode `10`; application ID remains `com.unique.select.notes`; Room schema remains `17`.

## Remaining work / limitations
- The full-screen export chooser is implemented for note/folder selections; attachment-only selections currently offer Share and Remove, not a separate per-file format export pipeline.
- Clicking an export format opens the export workflow for the selected notes/folders. A browsable in-app index of all previously imported files grouped by chosen extension is not yet implemented.
- The note editor is Blogger-inspired but is not a full rich-text/WYSIWYG editor. Formatting markers are stored in the note body.
- The ZIP bundle path and all attachment variants still require runtime/device tests. The ZIP contains the chosen document, note images, folder covers, note files, folder files and a manifest; JSON and 7z also preserve binary data.
- Standard 7z header encryption is not enabled by the current writer. A single generic entry name is exposed; note/folder names are inside the AES-encrypted JSON payload. Advanced solid-block and compression-level selection is not yet exposed.
- English remains the only fully translated language.
- A successful Android build, emulator test, real-device test and in-place update test have not yet been performed in this workspace.
- An in-place update still requires the exact signing certificate used by the installed app (or a valid Android signing-key rotation). Version code 10 and the unchanged application ID alone cannot overcome a signing-key mismatch.

## Compatibility
- `applicationId`: `com.unique.select.notes`
- Database file after successful migration: `unique.select.notes.db`
- Legacy database file accepted: `inotify.db`
- Room schema: `17`
- Version code: `10`
- Version name: `2.0`
