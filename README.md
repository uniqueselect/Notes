# Unique Select Notes 1.8

A local-first Android notes and folder application. The launcher label is **Notes**; the in-app product name is **Unique Select Notes**.

## Release identity

- Version: **1.8**
- Version code: **8**
- Application ID: `com.unique.select.notes`
- Room schema version: **17**
- Database filename: `inotify.db` (unchanged)
- Repository: [uniqueselect/Notes](https://github.com/uniqueselect/Notes)
- License: GNU General Public License v3.0

The package ID and database filename are retained. An in-place Android update also requires the same signing certificate (or a valid Android signing-key rotation) and a higher version code. Source code cannot recover a signing key used for a previously installed APK.

## v1.8 changes

- Single-selection actions now appear inside the selected list card, below its content. Multi-selection uses a confirmation check control and a full-screen, dimmed/blurred action surface.
- Selected note/folder numbers are read from stored assigned positions, shown in ascending order, and included in delete confirmations. The selection surface can save the selected number list as TXT.
- Multi-selection actions include independent Pin top / Unpin top, Pin notification / Unpin notification, and Pin both / Unpin both actions.
- Added Filter controls for creation date ranges, pinned items and timed items. Existing sort modes handle created/updated date, title alphabetic and numeric ordering.
- Added draggable 0–9 and A–Z quick-index rails in List display mode.
- Added folder file attachments using a dedicated Room table. Multiple arbitrary files can be attached to folders, opened, removed, and included in JSON/7z backup and restore. Existing saved notes can be selected and moved into the current folder.
- Changed image attachment to a separate image-only document picker, with URI permission persistence, image normalization, preview and status feedback.
- Added streaming decryption to cache files when opening large file attachments to reduce heap pressure.
- Added Room migration 16→17 for folder attachments. Existing notes, folders, identifiers and prior attachment metadata are retained.
- Stop Timers authenticates using Destructive Timer Lock independently of App Lock and Hidden Lock.
- Timer information is shown in note/folder cards, the note editor and pinned note/folder notifications.
- Timestamps include weekday and use the selected time zone and 12/24-hour format.
- Reworked selection menus, pin/unpin options, Delete All placement, Display label, language selector and export dialog sizing. Export background blur now has separate light/dark dimming.
- Protected spaces show an animated unlocked-state indicator and a contextual empty-state message.
- Folder counts are pre-aggregated rather than recalculated by scanning the notes list for every card.
- Removed the 10,000-note profiling benchmark. There is no fixed note-count cap; practical capacity is bounded by device storage, memory, database performance and operating-system limits.

## Backup format notes

- Normal 7z is a standard 7z archive containing the app's JSON backup, including folder attachments.
- Password-protected 7z uses an app-specific AES-GCM wrapper with the `.7z.enc` extension. It is not a native 7z AES-encrypted archive and must be restored inside Unique Select Notes.
- Password-protected JSON uses the app's encrypted backup envelope.
- JSON and 7z/7z.enc preserve binary folder attachments. TXT, Markdown, HTML, CSV and PDF are text/document exports and do not embed arbitrary binary files.
- PDF/HTML/TXT/Markdown/CSV are export formats; they are not importable. Restore accepts JSON and the app's 7z/7z.enc backups.
- A protected export's outer archive password is separate from individual note/folder PINs or passwords. Biometric Keystore keys cannot be transferred to another Android installation; re-enroll biometrics after restoring.

## Known limitations / not fully implemented

- Each note currently supports one image and one general file attachment. Multiple arbitrary attachments are supported at folder level, not yet as a collection on an individual note.
- Icon presentation remains a compact horizontal icon strip, not a multi-column file-manager grid. Icon-mode contextual actions are limited compared with List mode.
- Moving a folder into an encrypted destination folder is intentionally unavailable until folder key-layer transfer is implemented and tested. Root and nested unencrypted folder destinations are supported.
- The A–Z / 0–9 rails are available in List mode; they are not shown in Horizontal or Icons display modes.
- Filters provide predefined creation-date windows, pinned and timed states. Arbitrary custom date/time ranges are not yet provided; date/time/number/alphabet ordering is handled by Sort.
- Only English UI strings are currently translated.
- Timer execution and notification visibility remain subject to Android Doze and OEM background restrictions.

## Build and verification

Run **Build Unique Select Notes APK** in GitHub Actions. The workflow runs unit tests, builds a debug APK and runs Android emulator instrumentation tests.

For stable in-place updates, configure the same signing keystore used for the installed APK as repository secrets:

- `ANDROID_KEYSTORE_BASE64`
- `ANDROID_KEYSTORE_PASSWORD`
- `ANDROID_KEY_ALIAS`
- `ANDROID_KEY_PASSWORD`

The workflow uses the configured key for both debug and release builds. Without the secrets, the ephemeral GitHub runner's debug keystore is not stable between runs and the resulting APK may not update an APK installed from a previous workflow run.

This source package has not been compiled in the current workspace because no usable Android SDK/Gradle installation is available. GitHub Actions must pass before calling the APK build verified.

## License

GNU GPL v3.0. See `LICENSE`.
