# iNotify

**iNotify** is an offline-first, open-source Android notes application combining classic Android visual languages with a modern Material 3 Expressive interface.

## Current implementation

- Kotlin + Jetpack Compose
- Room-backed local notes
- Create, edit, pin, hide, archive, trash, restore and permanently delete notes
- Search note titles and bodies
- Four selectable appearance presets: Material 3 Expressive, Android 1.0-inspired, Android 2.0/Eclair-inspired and Android 3.0/Holo-inspired
- Persistent quick-capture notification using Android `RemoteInput`; captured notes enter the same Room database as in-app notes
- Notification-shade JSON backup to app-private storage
- In-app JSON export through Android's document picker and import with exact title/body duplicate avoidance

## Build on Ubuntu

Requirements: JDK 17+ and network access. The script bootstraps the official Android command-line tools (SHA-256 verified), installs Android SDK platform 36 and build-tools 36.0.0, and downloads Gradle 8.13 if it is not already installed.

```bash
export ANDROID_HOME="$HOME/Android/Sdk"
./scripts/build-ubuntu.sh
```

The debug APK is produced at:

```text
app/build/outputs/apk/debug/app-debug.apk
```

### GitHub Actions / Releases

Pushing to `main` builds a debug APK and uploads it as a workflow artifact.

Creating and pushing a version tag publishes a GitHub Release with the APK attached:

```bash
git tag v0.1.1
git push origin v0.1.1
```

Download the APK from the repository **Releases** page (`iNotify-<version>-debug.apk`).

## Backup behavior

The notification backup action writes a versioned JSON backup into iNotify's private app storage. In-app export writes a JSON backup to a user-selected location. Import merges notes while avoiding exact title/body duplicates. Notification backups are not currently written to a user-selected folder; that requires a folder authorization step in the app and remains a follow-up implementation item.

## Project status

This is an early implementation foundation, not yet a release-ready build. The source has not been compiled or tested on a physical Android device in this execution environment. The retro modes are currently palette/shape presets rather than complete historical UI recreations. See `IMPLEMENTATION_STATUS.md`.

## License

Apache-2.0
