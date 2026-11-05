# Unique Select Notes 1.6 — implementation status

This is a source-level status report. It does not claim a successful APK build or physical-device test.

## Implemented in the v1.6 source

- Version `1.6`, versionCode `6`, application ID `com.unique.select.notes`, Room schema version `15`.
- Room migrations through v15, including note protection metadata, folder biometric metadata, image paths, ordering indexes, folder cover paths and `parentFolderId`.
- Note PIN/password protection and biometric key wrapping using Android Keystore AES-GCM + `BiometricPrompt`. The editor now exposes biometric enrollment for a newly protected note after saving an encrypted draft. PIN/password remains the recovery route.
- Folder PIN/password protection and biometric key wrapping using Android Keystore AES-GCM + `BiometricPrompt`.
- Protected notes and protected drafts are stored encrypted and shown through the double-tap protected Notes view. Protected folders have corresponding protected views on Folders, Hidden, Archive and Trash navigation.
- Folder-level and note-level encryption can be layered; list rendering decrypts folder data before note-level protected data.
- Back/cancel from Hidden Lock and folder/note unlock dialogs returns to the prior page rather than forcing authentication. The shared destructive-action authentication gate has explicit Cancel and Authenticate actions; destructive actions route directly to it without a separate confirmation-plus-authentication sequence. Folder/note credential-unlock dialogs remain context-specific.
- Note and folder drafts autosave while typing and on editor close/app background. Drafts are excluded from their normal lists and exposed through draft-count controls.
- Quick notification title and description use independent RemoteInput actions and update the same draft even if Description is entered first.
- Quick Notes notification uses ongoing/no-clear flags, no auto-cancel, boot/update restoration and a re-post delete intent. The Persistent Notification setting controls ongoing behavior.
- Duplicate numbering normalization preserves sparse custom positions. Number normalization and assignment are partitioned by parent folder, lifecycle state, draft/protection state and encryption state, so unrelated lists no longer share numbering. Assigning a number shifts the affected range rather than clamping to list size. New notes/folders are inserted at position one within their own list; moves, restores, saves and permanent deletes compact the source list and insert at the destination top within Room transactions.
- Dedicated pinned-item management supports drag-to-reorder for pinned notes and folders using independent `pinnedOrder` values, separate from user-assigned note/folder numbers.
- Nested folders, subfolder creation from inside a folder, a dedicated folder-content state that preserves the Folders tab, parent navigation, hierarchy-aware backup and descendant-aware hide/archive/trash/restore/permanent deletion.
- Folder display Horizontal/List modes; folder cards include cover image, counts, Created/Updated timestamps, pin-to-top, notification pin, timer, backup, share and delete actions. Time-zone selection now uses a searchable, bounded dropdown.
- Note/folder images are normalized to 1280×720 and encrypted at rest with an Android Keystore app-scoped AES-GCM key. Legacy plaintext attachments are transparently encrypted on first read. Protected note images are hidden until note unlock; encrypted folder covers are hidden until folder unlock. JSON backups export decrypted image bytes and re-encrypt them on restore.
- Timer actions include Save, Hide, Archive, Move to Trash and Delete permanently. Timer actions are available from active, archived and trashed note cards, and folder cards. WorkManager unique work is tagged/cancelled for Trash/Delete, and Stop Timer clears those timers after App Lock or Hidden Lock authentication. Delete All cancels all scheduled timers before removing the records.
- Archive and Trash show notes by default; long-press switches to folders. Double-tap opens protected-folder views.
- Delete Requires Authentication is checked across note and folder trash/purge flows. When disabled, those flows do not request authentication.
- Settings include backup location, searchable language/time-zone dropdowns, 12/24-hour format, FAQ and About Us. The settings order starts Language, Time format, Time zone, FAQ and About Us; the settings surface intentionally has no title. About Us includes a hyperlink to `https://github.com/uniqueselect/Notes`.
- Exports include JSON, TXT, Markdown, HTML, CSV, PDF and 7z. Normal 7z is standard 7z. Password-protected 7z is an AES-GCM `.7z.enc` app container, not native 7z AES encryption. Restore supports JSON, normal 7z and app-protected `.7z.enc`.
- Added indexes for common active/hidden/archive/trash/order queries and instrumentation tests that record insert, query, filter and sort timings at 10,000 and 100,000 notes. A Delete All test checks that Room-backed active/hidden/archive/trash/folder count sources become empty immediately.

## Partially implemented / limitations

- Attachment files use an app-scoped Keystore key, not the individual note/folder PIN-derived key or biometric-wrapped data key. They are encrypted at rest and hidden in the UI while protected items are locked, but the attachment key is not individually gated by each item's credential.
- Protected 7z archives are app-specific encrypted containers; they cannot be opened directly by 7-Zip without restoring through the app.
- Export formats PDF/HTML/TXT/Markdown/CSV are supported, but those formats cannot be imported. Restore accepts JSON and the app's 7z formats.
- Sharing supports multi-image note selection and recursive folder/subfolder sharing through Android Sharesheet. Locked encrypted/protected content is excluded until unlocked. Non-image file attachments and rich formatting are not supported; the editor is intentionally plain-text only.
- FAQ is a basic screen; English is the only complete localization. The language selector is ready for future translations.
- Folder/Note PIN/password and biometric protection is implemented in source, but biometric enrollment, invalidation recovery and key lifecycle still require physical-device testing.
- Notification actions are split into title and description. Android System UI controls collapsed notification rendering and can hide actions; the app cannot force both input fields to remain visible in all collapsed layouts.
- Ongoing notification flags and restoration are implemented, but an ordinary notification cannot be guaranteed undismissable on every Android/OEM build without changing to a foreground-service design.
- WorkManager timers survive process/device restarts, but exact execution time can be delayed by Doze and vendor power management. Timer date/time pickers now use the selected time zone and 12/24-hour preference.

## Verification still required

- Full Gradle Android compilation, unit tests, APK assembly and signing verification.
- Run GitHub Actions emulator instrumentation tests and capture the 10,000- and 100,000-note timings.
- Physical-device tests for biometric unlock/recovery, notification persistence and collapsed actions, keyboard/editor insets, timer execution, folder hierarchy, and backup/restore.
- Migration regression test from actual v1.4 and v1.5 database files, not only synthetic SQLite fixtures.
- Large-database profiling on the target phone, including 50k/100k note collections and memory/scroll performance.

## Build environment

The current working environment has no usable Android SDK/Gradle installation. Kotlin parser checks show no syntax-class diagnostics, XML/YAML parsing and SQLite index checks pass, but these are not substitutes for Android compilation or emulator/device testing.
