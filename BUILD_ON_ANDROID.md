# Build Unique Select Notes 1.3

## GitHub Actions

1. Upload the contents of this directory to your repository root.
2. Push to `main` or `master`, or run **Build Unique Select Notes APK** manually from Actions.
3. Download `Unique-Select-Notes-v1.3-debug-apk` for testing.
4. For an installable release that can update future installations, configure the four signing secrets listed in README and download `Unique-Select-Notes-v1.3-release-apk`.

## Stable signing key

Generate a release key once and keep it private:

```bash
keytool -genkeypair -v -keystore unique-select-release.jks -alias unique-select -keyalg RSA -keysize 4096 -validity 10000
base64 -w0 unique-select-release.jks
```

Store the base64 output as `ANDROID_KEYSTORE_BASE64`, and add the keystore password, alias and key password as the other three GitHub Actions secrets. Never commit the `.jks` file or passwords.

## Android update identity

The Kotlin/Gradle namespace is `com.unique.select.notes`, but the Android application ID intentionally remains `com.inotify.notes`. Android uses the application ID and signing certificate to decide whether an APK is an update. Changing the application ID would install a separate app and would not update the existing v1.2 installation.

If v1.2 was installed from a GitHub Actions debug build whose temporary signing key is no longer available, that APK cannot be updated with a different signature. Back up the notes, uninstall v1.2 once, then install the signed v1.3 build. After that, keep the same release keystore for every future release.

## Build output

- Debug: `app/build/outputs/apk/debug/app-debug.apk`
- Release: `app/build/outputs/apk/release/app-release.apk`
