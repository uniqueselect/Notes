# Build Unique Select Notes 1.7

## GitHub Actions

1. Push this source tree to `https://github.com/uniqueselect/Notes`.
2. Open **Actions → Build Unique Select Notes APK → Run workflow**.
3. Wait for unit tests, debug assembly and Android emulator instrumentation tests.
4. Download `Unique-Select-Notes-v1.7-debug-apk` from the workflow artifacts.

### In-place update signing

Android updates require the same application ID and signing certificate. v1.7 retains `com.unique.select.notes`, `inotify.db`, and increments versionCode to 7.

Configure the same keystore used by the currently installed APK as these repository secrets:

- `ANDROID_KEYSTORE_BASE64`
- `ANDROID_KEYSTORE_PASSWORD`
- `ANDROID_KEY_ALIAS`
- `ANDROID_KEY_PASSWORD`

When configured, the workflow signs both debug and release artifacts with that key. Without them, GitHub Actions uses its ephemeral default debug key, which changes between runners and may be rejected as an update. If the installed APK came from a previous ephemeral CI debug build, its original private key is unavailable; no source change can bypass Android's signature check. Export a backup before considering uninstall/reinstall.

## Local Ubuntu build

`scripts/build-ubuntu.sh` requires JDK 21+, Android command-line tools, SDK platform 36, build-tools 36.0.0 and Gradle 8.13.0. It downloads missing official build tools and runs the debug assembly task.

## Database migration

Room schema advances from v15 to v16. The migration adds three nullable note attachment metadata columns. Existing notes, folders and their identifiers are retained.
