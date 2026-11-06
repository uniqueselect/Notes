# Build Unique Select Notes 2.0

## GitHub Actions

1. Push this source tree to `https://github.com/uniqueselect/Notes`.
2. Open **Actions → Build Unique Select Notes APK → Run workflow**.
3. The workflow runs unit tests and Android lint, assembles the debug APK, runs emulator instrumentation tests, and reports the signing certificate.
4. Download `Unique-Select-Notes-v2.0-debug-apk` from workflow artifacts. If a release keystore is configured, also download `Unique-Select-Notes-v2.0-release-apk`.

## In-place update signing

Version 2.0 retains `applicationId = com.unique.select.notes` and increments `versionCode` to 10. Room schema remains 17. The database file is migrated from `inotify.db` to `unique.select.notes.db` after SQLite WAL checkpointing.

Android still requires the installed app and update to use the same signing certificate (or an accepted signing-key rotation). Configure the exact keystore used by the installed APK as these repository secrets:

- `ANDROID_KEYSTORE_BASE64`
- `ANDROID_KEYSTORE_PASSWORD`
- `ANDROID_KEY_ALIAS`
- `ANDROID_KEY_PASSWORD`

The workflow uses this keystore for debug and release artifacts. Without these secrets, GitHub Actions uses its ephemeral debug keystore, which changes between runners and may be rejected as an update. If the installed app was signed with a prior ephemeral CI key, the original private key is not recoverable from the APK; no source change can bypass Android's signature verification. Export an app backup before considering uninstall/reinstall.

## Local Ubuntu build

`scripts/build-ubuntu.sh` requires JDK 21+, `ANDROID_HOME`, Android command-line tools, SDK platform 36, build-tools 36.0.0 and Gradle 8.13.0. If command-line tools are missing under an existing `ANDROID_HOME`, the script downloads the official tools and verifies their SHA-256 before installing SDK packages. It then runs `:app:clean :app:assembleDebug`.

## Database migration

The Room schema remains version 17; no SQL schema migration is required for 2.0. On first launch after update, the app checkpoints the legacy database WAL and renames `inotify.db` to `unique.select.notes.db`. If the checkpoint, journal cleanup or rename cannot be completed safely, it retains the old database filename rather than creating an empty database or risking user data.
