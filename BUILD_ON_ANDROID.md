# Build Unique Select Notes 1.6

## GitHub Actions (recommended)

1. Push this source tree to the app repository.
2. Open **Actions → Build Unique Select Notes APK → Run workflow**.
3. Wait for unit tests and `:app:assembleDebug` to complete.
4. Download `Unique-Select-Notes-v1.6-debug-apk` from the workflow artifacts.

A signed release APK is generated only when the four signing secrets are configured:

- `ANDROID_KEYSTORE_BASE64`
- `ANDROID_KEYSTORE_PASSWORD`
- `ANDROID_KEY_ALIAS`
- `ANDROID_KEY_PASSWORD`

Keep the same release keystore for every update. When the secrets are present, the workflow signs both debug and release APKs with that same key. Without them, the debug artifact uses the runner's default debug key, which is not stable across ephemeral CI runners. Android rejects updates signed with an unrelated key. If v1.4 was installed using a different debug key, the original key cannot be reconstructed from source; export data and reinstall if that key is unavailable.

## Ubuntu build

The `scripts/build-ubuntu.sh` helper requires JDK 21+, Android command-line tools, SDK platform 36, build-tools 36.0.0, and Gradle 8.13.0. It downloads missing official build tools and runs `:app:clean :app:assembleDebug`.

## Package identity

The application ID remains `com.unique.select.notes`, matching v1.4. Android can update v1.4 only if the signing certificate is the same (or validly rotated) and the version code increases. The app database migration advances to Room schema version 7.
