# Unique Select Notes 1.3 — implementation status

This is an incremental source update from v1.2. It has not yet passed a GitHub Actions build or physical-device validation.

## Implemented in source

- Version code 3 / version name 1.3.
- Kotlin namespace changed to `com.unique.select.notes`.
- Android application ID deliberately retained as `com.inotify.notes` to preserve update identity; see README for the unavoidable package-ID/signature rules.
- Existing Notes / Hidden / Archive / Trash navigation and neutral screenshot-derived palette retained.
- Light and Dark themes.
- App Lock and Hidden Lock settings with immediate switch state updates, no descriptive subtitle, PBKDF2-HMAC-SHA256 PIN/password verification, and BiometricPrompt.
- Main app lock re-engages when the activity enters the stopped lifecycle state.
- Main app content is blurred behind app-lock and hidden-lock prompts. Prompt copy is simplified to a short question.
- Room schema v3 with explicit v1-to-v2 and v2-to-v3 migrations; existing `inotify.db` filename retained.
- Note and folder entities; folder pinning, normal/password-protected folder creation, moving selected notes, folder deletion, list/horizontal folder display, and encrypted note fields using PBKDF2-derived AES-GCM keys.
- Multi-select notes and folders, bulk move, bulk delete, and authenticated deletion for older selected notes or all notes/folders.
- Newest/oldest, updated-time, name, numeric and folder sorting.
- Creation/update timestamps retained as epoch milliseconds and displayed to millisecond precision in the app and pinned-note notifications.
- Quick-capture and pinned-note create/edit actions use notification RemoteInput broadcasts rather than launching the full-screen note editor.
- Quick notification includes New Note, Backup All, Close and Delete All actions; Android/OEM UI decides how many actions are visible while collapsed.
- Pinned note notifications include Edit, Unpin, Backup This Note, Backup All and Remove. Encrypted note contents are not exposed in notification text; editing an encrypted note requires unlocking its folder in the app.
- Normal JSON backups and password-protected AES-256-GCM backups; folder metadata and encrypted note data are included in backups.
- Backup individual notes, all notes, or selected folders; saved/different folder selection via Android Storage Access Framework.
- GNU General Public License v3.0 text included.
- About Us screen refreshed with version, developer label, license and technology details.
- GitHub Actions debug build plus optional signed release build when a persistent keystore is configured through repository secrets.

## Not yet verified / limitations

- No Android SDK/Gradle build could be run in this environment. GitHub Actions is the first authoritative compile check.
- No physical-device test has been run. RemoteInput support for multiple input fields varies by Android version and OEM notification UI; this needs testing on the target phone.
- Android may collapse or hide notification actions; an app cannot force every action to remain visible in the collapsed notification shade.
- Existing v1.2 debug APK may reject the v1.3 APK if its original ephemeral GitHub Actions debug signing key is unavailable. The application ID is preserved, but Android also requires the same signing certificate. See README.
- The exact repository URL was not included in the supplied source archive; About Us currently identifies this as not configured. Insert the canonical URL before publishing.
- Encrypted-folder edits from notification RemoteInput are intentionally redirected to app unlock because a notification receiver cannot safely access the in-memory folder password. Ordinary pinned notes support inline editing.
- Folder restore/import and encrypted-folder password preservation are implemented in backup payload parsing, but merge/collision behaviour needs real backup/restore tests.
- Bulk deletion of older notes and Delete All use the configured App Lock credential/biometric method. If no App Lock credential exists, the destructive action is blocked until one is configured.
- Security recovery, lockout policy, clipboard/screenshot hardening, notification redaction policy, and independent security review remain release-hardening work.

## Release gate

Do not call this production-ready until CI compiles, migration from an actual installed v1.2 database is tested, backup/restore and encrypted-folder tests pass, and notification/security flows are tested on the target Android device.
