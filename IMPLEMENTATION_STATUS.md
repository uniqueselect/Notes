# Unique Select Notes 1.7 — implementation and verification status

This is a source-level report. It does not claim a successful Android APK build or physical-device test.

## Implemented in source

- Release identity: application ID `com.unique.select.notes`, version `1.7`, versionCode `7`, Room schema `16`, database filename `inotify.db`.
- Room migration 15→16 adds `fileAttachmentPath`, `fileAttachmentName` and `fileAttachmentMimeType` without changing existing note data.
- Removed the 100,000-note profiling instrumentation test. There is no hard-coded note/folder count limit; capacity depends on device storage, memory and runtime performance. The 10,000-note test remains configured but has not been run in this environment.
- Export/share selector for notes and folders with JSON, TXT, Markdown, HTML, CSV, PDF and 7z options. Protected source items force a password-protected JSON or `.7z.enc` container. Folder hierarchy and protection metadata are retained in JSON/7z backups.
- PDF writer is invoked directly rather than passing PDF through the unsupported text export branch. XZ dependency is included for 7z compression.
- One image plus one general file attachment per note. Images are normalized to 1280×720; generic files are copied as encrypted app-scoped AES-GCM data. Both are serialized into JSON backups and restored to encrypted local files.
- Android Sharesheet `SEND`/`SEND_MULTIPLE` accepts incoming files and images before editor launch; editor also exposes image/file pickers above the note body.
- Separate Destructive Timer Lock setting with PIN/password/biometric setup and independent authentication before scheduling permanent-delete timers. It does not require App Lock or Hidden Lock.
- Settings order: App Lock, Hidden Lock, Persistent Notification, Delete Requires Authentication, Destructive Timer Lock, Time zone, Time format, Language, About Us, FAQ. Settings are individually contained blocks; backup location and pinned/display management were removed from Settings.
- Home-screen Pinned and Display format controls beside the add button. Display formats: List, Horizontal, Icons. Icon mode uses compact note/folder tiles; long press opens selection actions.
- Notes and folders have separate pinned managers. Pinned positions support drag gestures and direct numeric assignment. Notes manager no longer lists folders; folders manager no longer lists notes.
- Archive and Trash note/folder cards expose pin, hide, restore and move actions as appropriate. Folder moves support root or active unencrypted parent folders. Moving a note out of Trash/Archive clears lifecycle flags within the repository move operation.
- Move note and move folder dialogs use timer-menu-style cards. Individual protected-note moves request note unlock and, where required, source-folder unlock before showing the destination selector. Moving a folder restores its folder subtree and lifecycle-marked notes.
- Notification pin IDs are now tag-based (`unique-select-note-ID` / `unique-select-folder-ID`) with unique PendingIntent data URIs. Old integer-ID notifications are cleared once on upgrade. Hidden/Archive/Trash notes and folders can be notification-pinned.
- Visible numbering follows current sorted order; folder lists honor selected sort mode. Number badges are bordered/clickable. Existing vertical spacing is retained between list cards.
- Editor action row is two balanced rows of four controls; Save is always visible without horizontal scrolling.
- Export dialog clears stale status messages when the format/type/destination changes and applies a dim/blur-behind window treatment.
- CI workflow artifact names updated to v1.7; debug builds use the configured release keystore when the four signing secrets are present.

## Partially implemented / not implemented

- General file attachment support is currently one file plus one image per note. Multiple arbitrary files per note are not implemented.
- Icon mode is a horizontal strip, not a responsive multi-column file-manager grid.
- Folder move destinations exclude encrypted folders. Moving into an encrypted destination needs a verified encryption-key transfer path.
- Protected archive exports require an export password and preserve per-note/folder PIN/password metadata. Biometric Keystore wrapping is device-specific and cannot be ported in an archive; biometric re-enrollment is required after restore. A portable archive protected directly by biometrics is not implemented.
- Drag reorder and all timer actions are source-level changes only; they have not been exercised on a physical Android device. Numeric pinned-position assignment is available as an alternative.
- Confirmation messages are implemented for timer scheduling, move operations and selected lifecycle actions, but not every individual/bulk action has a fully standardized result message yet.
- The app cannot promise literal unlimited notes/files. It has no arbitrary count cap; the device's storage, memory, database performance and file-system limits remain the boundary.

## Update compatibility

- The v1.5 source confirms `applicationId = com.unique.select.notes` and database filename `inotify.db`; v1.6 retains the same values. v1.7 keeps both and increments versionCode to 7.
- Android requires the installed APK and update APK to have the same signing certificate (or a valid signing-key rotation). The previous v1.6 workflow built debug APKs without injecting the persistent keystore into the debug build step. An APK produced by an ephemeral GitHub runner may therefore have a one-off debug signature. Such a signature cannot be reconstructed from source. The v1.7 workflow now passes the configured keystore secrets to debug and release builds, but the secrets must match the key used by the installed APK.

## Verification status

- Kotlin parser scan: no syntax/parser diagnostics. This is not Android type-checking or compilation; the standalone compiler was run without Android/Compose/Room dependencies.
- XML and workflow YAML parsing: pending final packaging check.
- Room 15→16 migration SQL: pending final synthetic SQLite check.
- Gradle Android compilation, unit tests, APK assembly/signing, emulator instrumentation tests and physical-device tests: not run. The workspace has no usable Android SDK/Gradle installation and the earlier SDK download attempt was blocked by network/DNS.

## Required external verification

1. Run GitHub Actions with the same signing keystore as the installed app.
2. Confirm `:app:testDebugUnitTest`, `:app:connectedDebugAndroidTest` and `:app:assembleDebug` pass.
3. Install over the current app without uninstalling; verify existing notes/folders survive Room migration 15→16.
4. Test protected share/export/restore, image/file attachments, timer expiry, notification pin identity, drag reorder, and dark/light export dialogs on the target phone.
