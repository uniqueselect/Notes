# Unique Select Notes

Version 1.3 — an open-source, local-first Android notes application.

## v1.3 work

- Retains the existing Notes / Hidden / Archive / Trash navigation and the neutral charcoal, grey, pale-lavender and slate visual palette.
- Renames the Kotlin namespace to `com.unique.select.notes`.
- Keeps the installed application ID `com.inotify.notes` for Android update compatibility. Changing the application ID to `com.unique.select.notes` would make Android treat this as a different app and would prevent an in-place update.
- Adds Room migration support for folders and encrypted-note metadata while preserving the v1.2 database filename.
- Adds normal and password-protected folders, folder pinning, list/horizontal folder presentation, moving selected notes, and folder metadata in backups.
- Adds multi-select note actions, date/time/name/numeric/folder sorting, and millisecond timestamps.
- Uses inline notification RemoteInput actions for quick note creation and pinned-note editing rather than opening the full-screen editor.
- Adds privacy blur behind app/hidden authentication gates and simplified unlock prompts.
- Uses GNU GPL version 3.0.

## Build

The GitHub Actions workflow builds a debug APK on every push to `main`/`master` or manual workflow dispatch. It also builds a signed release APK when the repository has these Actions secrets configured:

- `ANDROID_KEYSTORE_BASE64`
- `ANDROID_KEYSTORE_PASSWORD`
- `ANDROID_KEY_ALIAS`
- `ANDROID_KEY_PASSWORD`

The release keystore must be kept private and backed up securely. Android requires both the same application ID and the same signing certificate to update an installed app.

## Important upgrade note

The application ID remains `com.inotify.notes` so the app identity is compatible with v1.2. The source namespace is `com.unique.select.notes`. If the currently installed v1.2 APK was signed with a temporary GitHub Actions debug key that is no longer available, Android will reject an update signed with a different key. In that case, export/backup your notes, uninstall the old APK once, and install the new v1.3 build. Configure a persistent release keystore for future updates.

## Repository metadata

Developer display name: Unique Select. Canonical repository URL must be inserted before publishing because it was not present in the supplied source archive.
