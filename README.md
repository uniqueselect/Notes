# Unique Select Notes 1.5

A local-first Android notes application. The launcher label is **Notes**; the in-app product name is **Unique Select Notes**.

## v1.5 engineering changes

- Version code/name: `5` / `1.5`; application ID remains `com.unique.select.notes`.
- Added Room migrations through schema version 7 for drafts, folder state, ordering, and expiry metadata.
- Added debounced draft autosave, immediate draft persistence when the editor closes or the app backgrounds, and explicit draft status. Encrypted-folder drafts are encrypted before being written.
- Quick notification title and description are separate RemoteInput actions and update one quick-capture draft in sequence. Pinned-note notifications use separate title and description actions as well.
- Quick Notes is ongoing when Persistent Notification is enabled, is restored on boot, and has a re-post action. Android notification permission/channel controls still apply.
- Notes and folders have persistent ordering and user-editable position numbers. New notes/folders are placed at position one.
- Folder page includes counts, Created/Updated timestamp chips, pin-to-top, backup, share, delete, selection, selected-folder export, and timer entry points.
- Folder encryption supports PIN and password credentials. Biometric unlock for encrypted folders remains pending until a per-folder key can be safely wrapped with Android Keystore and released through BiometricPrompt.
- Note editor uses an inset rounded surface with system-bar spacing and bottom-reachable Save, Pin, Hide, Backup, Share, Delete, and Cancel actions.
- Added note/folder expiry scheduling using WorkManager. Expiry actions can hide or delete; delete timers can be stopped together after authentication.
- Added selected-folder JSON backup and folder sharing through Android Sharesheet.
- About Us is reduced to title, developer, repository and license data blocks. Repository URL remains unconfigured because the canonical repository URL was not provided.

## Android notification behavior

Android System UI decides how notification actions are displayed in collapsed and expanded states. The app now offers separate Title and Description reply actions; it cannot force two simultaneous editable text boxes to be visible in the collapsed notification. Persistent notifications use the ongoing-notification flag. Users can still disable notifications or the channel, and some OEM/System UI behavior may differ.

## Package identity and update behavior

The application ID remains `com.unique.select.notes`, as in v1.4. Updates require the same signing certificate (or valid signing-key rotation) and a version code not lower than the installed build. When the persistent keystore secrets are configured, both CI debug and release APKs use that key. Without those secrets, the debug APK uses the runner's default debug key. If the installed v1.4 APK was signed with a different/ephemeral key, Android will reject the update; that original signing key must be recovered or the old app must be uninstalled after exporting its data.

## Build

Run **Build Unique Select Notes APK** in GitHub Actions. It runs unit tests and `:app:assembleDebug`; a signed release APK is produced only when these secrets are configured:

- `ANDROID_KEYSTORE_BASE64`
- `ANDROID_KEYSTORE_PASSWORD`
- `ANDROID_KEY_ALIAS`
- `ANDROID_KEY_PASSWORD`

Do not commit keystores or passwords.

## License

GNU General Public License v3.0. See `LICENSE`.
