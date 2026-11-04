# Unique Select Notes 1.4

A local-first Android notes application. The launcher label is **Notes**; the in-app product name is **Unique Select Notes**.

## v1.4 source changes

- Android application ID: `com.unique.select.notes`.
- Kotlin namespace: `com.unique.select.notes`.
- Version code/name: `4` / `1.4`.
- Added a Room migration for the separate **Pin to Top** state while preserving existing database schema upgrades.
- Added separate Notes and Folders navigation pages, full-width search, folder and sort controls, and live item counts.
- Added pin choices for top-of-list and notification-bar pinning.
- Added distinct creation/update timestamp chips, default 12-hour time display, selectable 12/24-hour format, and time-zone selection.
- Added a full-screen editor with lightweight Markdown formatting controls and Plain Mode.
- Added a multi-selection export entry point for normal/password-protected JSON backup.
- Added a persistent Quick Notes notification preference and removed the explicit Close action.
- Added a Notes launcher label and AI-generated launcher icon.
- Added a delete-authentication preference.

## Important package identity change

The Android application ID changed from `com.inotify.notes` to `com.unique.select.notes` as requested. Android therefore treats v1.4 as a **separate application**, not an in-place update. The old app's private database cannot be read by the new package. Export a backup from the old app and import it into v1.4. Also, updates to v1.4 require the same signing certificate used for its first installation; keep a persistent release keystore in GitHub Actions.

## Build

Run the repository workflow **Build Unique Select Notes APK**. It runs `:app:testDebugUnitTest` and `:app:assembleDebug`, then uploads the debug APK. A signed release APK is produced only when the four signing secrets described below are configured.

GitHub Actions secrets for release signing:

- `ANDROID_KEYSTORE_BASE64`
- `ANDROID_KEYSTORE_PASSWORD`
- `ANDROID_KEY_ALIAS`
- `ANDROID_KEY_PASSWORD`

Do not commit the keystore or passwords to the repository.

## Scope and verification

This source is an incremental v1.4 engineering build, not a claim that every requested v1.4 item is finished. See `IMPLEMENTATION_STATUS.md` for implemented, partial, and deferred work. Android compilation and physical-device testing must be verified by the repository's GitHub Actions workflow and on-device testing.

## License

GNU General Public License v3.0. See `LICENSE`.
