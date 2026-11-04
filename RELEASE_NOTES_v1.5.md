# Unique Select Notes 1.5 — release notes

## Main changes

- Automatic note and folder draft recovery.
- Separate title and description reply actions for Quick Notes and pinned-note notifications.
- Stronger ongoing Quick Notes notification behavior and restoration on boot/app update.
- Folder-page controls, timestamps, numbering, long-press selection, bulk encryption, backup, sharing, timers, and authenticated deletion.
- Custom numbering/reordering for notes and folders.
- Inset note editor with bottom action icons and selected-text Bold control.
- Note/folder Hide and Delete timers, including bulk scheduling and authenticated stopping of all delete timers.
- FAQ and English language selector.
- Corrected saved-backup-location flow: a valid saved folder is used directly; only a missing/unavailable saved folder opens the picker.
- Room database migrations through schema version 7.

## Known limitations

- Encrypted-folder biometric unlock is not implemented; PIN/password are available.
- Rich text is still Markdown-backed, not full WYSIWYG; rich clipboard preservation is not implemented.
- Title and Description are separate notification actions, not two simultaneous text boxes. Collapsed action display is controlled by Android System UI.
- Sharing is plain text; advanced formatting/attachments are not preserved.
- 7z archives and additional export formats are not implemented.
- Only English is localized.
- Large-database profiling and physical-device validation remain outstanding.

## Build verification

Source/static checks pass. A full Android Gradle build and device test have not been completed in the current environment because Android SDK and Gradle are unavailable. The GitHub Actions workflow is configured to run unit tests and assemble the debug APK.
