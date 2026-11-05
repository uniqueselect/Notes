# Unique Select Notes 1.7

A local-first Android notes and folder application. The launcher label is **Notes**; the in-app product name is **Unique Select Notes**.

## Release identity

- Version: **1.7**
- Version code: **7**
- Application ID: `com.unique.select.notes`
- Room schema version: **16**
- Database filename: `inotify.db` (unchanged)
- Repository: [uniqueselect/Notes](https://github.com/uniqueselect/Notes)
- License: GNU General Public License v3.0

The package ID and database filename are retained from v1.5/v1.6. An in-place Android update also requires the same signing certificate (or a valid Android signing-key rotation) and a higher version code. Source code cannot recover a signing key used for a previously installed APK.

## v1.7 changes

- Select an export/share format for saved notes and folders: JSON, TXT, Markdown, HTML, CSV, PDF or 7z. Protected source items force a password-protected JSON or `.7z.enc` export container.
- Protected folder exports retain folder hierarchy and per-item protection metadata. Biometric Keystore wrapping is device-bound; restored protected items may require PIN/password recovery and biometric re-enrollment.
- The editor supports one normalized image and one general file attachment per note. General files are encrypted at rest, included in JSON/7z backups and can be shared to the app through Android Sharesheet before opening the editor.
- Separate Destructive Timer Lock with its own PIN, password or biometric setup. Permanent-delete timers require this lock independently of App Lock and Hidden Lock.
- Compact block-based Settings menu with the requested order. Backup-location controls are no longer in Settings; export destinations are selected in the export flow.
- Pinned management is contextual: Notes opens pinned-note management and Folders opens pinned-folder management. Pinned positions can be dragged or assigned numerically.
- Display format controls beside the add button: List, Horizontal and Icons. Icons mode renders compact note/folder tiles; long-press enters the selection action panel.
- Archive and Trash support pinning, hiding and moving notes/folders. Folder moves restore the contained folder tree and lifecycle-marked notes; destinations are root or active, unencrypted parent folders.
- Note/folder move dialogs use card-based destination selection.
- Note and folder notification pins use distinct tags and per-item PendingIntent URIs to prevent ID collisions and accidental actions on another item. Hidden, Archive and Trash items can also be notification-pinned.
- Note/folder identifiers use bordered number blocks; visible list numbers follow the current sorted order. Folder sorting now follows the selected sort mode.
- Editor actions are arranged in two balanced rows of four. Image and file attachment controls sit above the note body.
- PDF export routes through the PDF writer. The XZ runtime dependency required by 7z export is included.
- Removed the 100,000-note profiling test. There is no fixed note-count cap; practical capacity is bounded by the device's available storage, memory and performance.

## Backup format notes

- Normal 7z is a standard 7z archive containing the app's JSON backup.
- Password-protected 7z uses an app-specific AES-GCM wrapper with the `.7z.enc` extension. It is not a native 7z AES-encrypted archive and must be restored inside Unique Select Notes.
- Password-protected JSON uses the app's encrypted backup envelope.
- PDF/HTML/TXT/Markdown/CSV are export formats; they are not importable. Restore accepts JSON and the app's 7z/7z.enc backups.
- A protected export's outer archive password is separate from the individual note/folder PIN or password. Biometric Keystore keys cannot be transferred to another Android installation; re-enroll biometrics after restoring.

## Known limitations

- Each note currently supports one image and one general file attachment, not multiple arbitrary file attachments.
- Folder moves currently target root or active unencrypted folders. Moving into an encrypted destination folder is intentionally unavailable until key-layer transfer is implemented and verified.
- Icon presentation is a compact horizontal icon strip rather than a multi-column grid.
- Protected backups require an export password; biometric-only archive protection is not portable. The restored note/folder's PIN/password remains the recovery mechanism.
- Only English UI strings are currently translated.
- Android System UI and OEM policy control notification visibility and timer execution may be delayed by Doze or vendor power management.

## Build and verification

Run **Build Unique Select Notes APK** in GitHub Actions. The workflow runs unit tests, builds a debug APK and runs Android emulator instrumentation tests. The 10,000-note instrumentation test remains; the 100,000-note profiling test has been removed.

For stable in-place updates, configure the same signing keystore used for the installed APK as repository secrets:

- `ANDROID_KEYSTORE_BASE64`
- `ANDROID_KEYSTORE_PASSWORD`
- `ANDROID_KEY_ALIAS`
- `ANDROID_KEY_PASSWORD`

The workflow uses the configured key for both debug and release builds. Without the secrets, the ephemeral GitHub runner's debug keystore is not stable between runs and the resulting APK may not update an APK installed from a previous workflow run.

This source package has not been compiled in the current workspace because no usable Android SDK/Gradle installation is available. GitHub Actions must pass before calling the APK build verified.

## License

GNU General Public License v3.0. See `LICENSE`.
