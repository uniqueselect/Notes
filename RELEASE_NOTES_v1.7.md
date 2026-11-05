# Unique Select Notes 1.7

## Bug fixes

- Corrected PDF export routing and added the missing XZ runtime dependency for 7z archives.
- Replaced colliding notification IDs and PendingIntent request codes with per-item tags and URI identities.
- Cleared stale notifications from the previous integer-ID scheme during the one-time v1.7 upgrade.
- Fixed folder sorting to respect the selected sort mode and made displayed note/folder numbers follow visible order.
- Moving notes out of Archive/Trash now clears their old lifecycle flags in the move transaction.
- Removed the 100,000-note profiling test.
- Fixed bulk timer selection loss by snapshotting selected note/folder IDs before the asynchronous date/time picker opens.

## Features and UI

- Added a format chooser to note/folder export and sharing, including password-protected JSON and 7z containers.
- Protected folder exports preserve hierarchy and require an outer export password.
- Added one generic file attachment per note alongside the existing normalized image attachment. Attachments are encrypted at rest and included in backup/restore.
- Added Android Sharesheet input for files/images, allowing an attachment to open as a new note draft.
- Added independent Destructive Timer Lock with PIN, password or biometric authentication.
- Reordered Settings and moved Pinned/Display format controls beside the home add button.
- Added List, Horizontal and Icons display formats.
- Split pinned-note and pinned-folder management, added manual pinned positions, and retained drag-reorder gestures.
- Added pin/hide/move actions to Archive and Trash for notes and folders.
- Reworked note/folder move dialogs to use card-based destinations.
- Replaced the editor's horizontal action strip with two balanced rows of four controls.
- Added bordered number badges and a blurred/dimmed export-dialog background.

## Verification

Source-level changes and static parser checks are not equivalent to an Android build. The v1.7 APK, Room migration on a real v1.6 database, emulator tests and physical-device behavior still require GitHub Actions and target-device verification.
