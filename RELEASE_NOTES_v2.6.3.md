# Unique Select Notes 2.6.3 — Web Stack Rehaul

## Interface and storage

- Replaced the Kotlin notes screens with an offline HTML, CSS, and JavaScript application hosted in a small Android WebView shell.
- Reworked the dashboard using the HotspotManager screenshot reference: compact status summary, segmented navigation, dense note cards, and button pagination. The main workspace fits on screen without horizontal or vertical scrolling.
- Moved notes, folders, filters, sorting, and preferences into a new IndexedDB workspace.
- Added rich text editing, note and folder actions, cover images, folder file collections, and JSON or 7z backups. Backup and attachment data transfer uses small chunks. Android stores picked attachments encrypted in app-private storage.

## Fresh-install behavior

- Version 2.6.3 (`versionCode` 19) stores its workspace in the `unique-select-notes-263` IndexedDB database.
- It does not migrate the old Room database. Restore a compatible JSON or 7z backup from More → Restore backup.
- The standalone APK is signed with a test key, so it is intended for testing and will not update an installation signed with another key.

## Known gaps

- 7z export uses Copy compression and is not password protected. Some 7z compression methods, including LZMA variants, are not included in the standalone test APK; JSON restore is available as a fallback.
- Expiry actions run while the Notes workspace is open or when it returns to the foreground. Background notifications and the old notification shortcuts are not connected to IndexedDB.
- The previous biometric and protected-folder gates, multi-selection actions, and imported-file history are not included in this web version.
