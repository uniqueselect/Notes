# Build Unique Select Notes directly on Android

## Recommended FOSS IDE: Code on the Go

Use the official Code on the Go (CoGo) app by App Dev for All:

- Official download and setup: https://appdevforall.org/code-on-the-go/
- Source code (GPL-3.0): https://github.com/appdevforall/CodeOnTheGo
- Current release page: https://github.com/appdevforall/CodeOnTheGo/releases

The project build files are aligned to the CoGo 26.44 toolchain documented on 31 October 2026:
- Gradle 9.6.1
- Android Gradle Plugin 9.3.1
- Kotlin 2.3.21
- Android SDK platform 36

CoGo's published requirements are Android 9+, ARM32 or ARM64, around 3.5 GB free storage and about 4 GB free RAM recommended.

## Steps

1. Install **Code on the Go** from the official App Dev for All website. Choose the 64-bit ARM APK for most modern Android phones. Complete its first-run toolchain/assets setup.
2. Download and extract `Unique Select Notes-cog-1.2.zip` using your file manager. Keep the extracted folder in ordinary internal storage, not inside the ZIP viewer.
3. Open Code on the Go. Use its Projects screen to open/import the extracted `Unique Select Notes` project folder (the folder containing `settings.gradle.kts`).
4. Allow Gradle project sync to finish. Keep internet enabled for the first sync so uncached AndroidX, Room, Compose and KSP artifacts can be fetched.
5. If sync/build reports that Gradle is running in offline mode and an artifact is missing, open CoGo Preferences → Build & Run → Additional Gradle flags and remove `--offline`, then sync again.
6. Run the IDE's **Build/Quick Build** action for the `app` module, or open its terminal and run the Gradle task `:app:assembleDebug`.
7. When the build succeeds, find the APK at:
   `app/build/outputs/apk/debug/app-debug.apk`
8. Tap the APK in CoGo's build output/file browser to install it. Approve Android's “Install unknown apps” permission for CoGo or the file manager if prompted.

## Important CoGo toolchain note

CoGo 26.38+ moved to Gradle 9.6.1 / AGP 9.3.1 / Kotlin 2.3.21. This project uses AGP's built-in Kotlin support and the separate Compose compiler plugin, following CoGo's current migration guidance. Do not re-add `org.jetbrains.kotlin.android` to the app module; AGP 9 already supplies built-in Kotlin.

## Desktop alternative

Android Studio is a desktop IDE, not an Android phone app. On a Windows, macOS or supported Linux computer, install Android Studio from https://developer.android.com/studio and open this same project folder. Install Android SDK platform 36 when prompted, use JDK 21 or newer as required by the selected Android Gradle Plugin, then run **Build → Build Bundle(s) / APK(s) → Build APK(s)**. Android Studio can also deploy directly to a connected Android phone.

## Status

This is a source project package, not a prebuilt APK. The project has not yet been compiled or device-tested in this ChatGPT execution environment. A successful CoGo/Gradle build is still required before treating the APK as installable/release-ready.
