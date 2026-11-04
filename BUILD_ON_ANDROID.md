# Build Unique Select Notes 1.4

The supported build path for this package is GitHub Actions:

1. Upload the contents of this directory to the root of your GitHub repository.
2. Push to `main`/`master`, or run **Actions → Build Unique Select Notes APK → Run workflow**.
3. Wait for the unit-test and debug-APK build steps.
4. Download `Unique-Select-Notes-v1.4-debug-apk` from the workflow artifacts.
5. Install the APK and test on a physical device.

A signed release APK is also produced when `ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, and `ANDROID_KEY_PASSWORD` are configured as GitHub Actions secrets. Use the same keystore for every subsequent update.

## Package identity warning

The requested application ID is `com.unique.select.notes`. This differs from v1.3's `com.inotify.notes`, so Android installs v1.4 as a separate app. Export a backup from v1.3 and import it into v1.4. The app cannot silently migrate the old package's private database.

The workflow uses JDK 21, Gradle 9.6.1, Android SDK platform 36 and Build Tools 36.0.0.
