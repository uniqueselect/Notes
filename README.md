# Unique Select Notes 1.6

A local-first Android notes and folder application. The launcher label is **Notes**; the in-app product name is **Unique Select Notes**.

## Release identity

- Version: **1.6**
- Version code: **6**
- Application ID: `com.unique.select.notes`
- Room schema version: **15**
- Repository: [uniqueselect/Notes](https://github.com/uniqueselect/Notes)
- License: GNU General Public License v3.0

The application ID is unchanged from v1.4/v1.5. Updating still requires the same signing certificate (or valid signing-key rotation) and a version code that is not lower than the installed version. If the installed APK was signed with a different temporary debug key, Android will reject an in-place update. Export the backup before uninstalling if the original signing key cannot be recovered.

## v1.6 feature work

- Separate protected Notes and protected Folders views, accessed by double-tapping their navigation icons. Hidden, Archive, and Trash also expose protected-folder views by double-tapping their icons; Hidden Lock remains enforced.
- Note and folder PIN/password protection with Android Keystore AES-GCM key wrapping and strong biometric unlock. PIN/password remains the recovery method if biometric enrollment invalidates a Keystore key.
- Protected note drafts are encrypted before Room persistence and are kept out of the normal Notes list.
- Persistent note/folder draft autosave, including editor dismissal and app backgrounding.
- Independent notification reply actions for note title and description; both update the same quick-capture draft regardless of which action is used first.
- Ongoing/no-clear Quick Notes notification flags, boot/update restoration, and a re-post delete intent. Notification permission, channel settings, System UI and OEM behavior still apply.
- Number normalization for duplicate positions, sparse custom numbering (including values such as 100), and a drag-reorder management view for pinned notes/folders.
- Nested folders, subfolder creation from inside a folder, parent navigation, descendant-aware hide/archive/trash/restore/delete, and nested-folder backup.
- Folder cards with cover images, counts, timestamps, pin-to-top, notification pinning, timer, backup, share and delete actions. Horizontal/List presentation is configurable.
- 1280×720 normalized image attachments for notes and folders. JSON backups include image bytes, so attachments can be restored on another installation.
- WorkManager timers for Save, Hide, Archive, Move to Trash and Delete permanently. Stop Timer cancels scheduled Trash/Delete timers.
- Archive and Trash views for notes by default; long-press their navigation icons to show folders. Note restore/move workflows are provided from the corresponding lists.
- Backup location selection in Settings; JSON, TXT, Markdown, HTML, CSV and PDF export; normal 7z export/import; and password-protected backup formats.
- Database indexes for common list/filter/order paths and an Android instrumentation scale test for 10,000 notes.
- Settings order and About Us data blocks updated. About Us links to the repository above.

## Backup formats

- **Normal 7z** is a standard 7z archive containing the app's JSON backup.
- **Password-protected 7z** is an AES-GCM encrypted app container with the `.7z.enc` extension. It contains a 7z archive, but it is not a native 7z AES-encrypted archive and must be restored inside Unique Select Notes.
- Password-protected JSON uses the app's encrypted backup envelope.
- PDF/HTML/TXT/Markdown/CSV are export formats; the restore workflow currently imports JSON backups and the app's 7z/7z.enc backups, not arbitrary documents in those formats.

## Security and platform limitations

- Note and folder text data is encrypted at rest when protected. Image attachments and folder cover images are currently stored as local image files; they are included in backups but are **not yet encrypted at rest** for protected notes/folders.
- Android System UI controls collapsed notification action rendering. Separate title and description reply actions are available, but two simultaneous editable fields cannot be forced to stay visible in every collapsed notification layout.
- `setOngoing(true)` and `FLAG_NO_CLEAR` improve persistence, but ordinary notifications can still be affected by notification permission/channel settings, System UI policy and OEM behavior. The app does not run an unnecessary foreground service solely to prevent dismissal.
- Timer work survives app closure and device reboot through WorkManager, but Android power management may delay actual execution.
- Only English UI strings are currently translated; the language selector is present but additional translations remain future work.

## Build and verification

Run **Build Unique Select Notes APK** in GitHub Actions. The workflow runs unit tests, assembles the debug APK, and launches an Android emulator to run instrumentation tests, including the 10,000-note database scale test.

For a signed release APK, configure these repository secrets:

- `ANDROID_KEYSTORE_BASE64`
- `ANDROID_KEYSTORE_PASSWORD`
- `ANDROID_KEY_ALIAS`
- `ANDROID_KEY_PASSWORD`

Do not commit keystores or passwords. This source archive has not been compiled in the current workspace because an Android SDK/Gradle installation is not available here; the GitHub Actions result is required before calling the APK build verified.

## License

GNU General Public License v3.0. See `LICENSE`.
