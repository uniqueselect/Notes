# iNotify implementation status — 0.1.1 build preparation

## Implemented in source
- Android application module using Kotlin, Jetpack Compose and Room.
- Local persistence and flows for active, hidden, archived and trashed notes.
- Create/edit, pin/unpin, hide/unhide, archive/unarchive, trash, restore and permanent deletion operations.
- Search across note title and body.
- Four selectable appearance presets. Retro presets currently change palette and card geometry; they are not yet full historical UI recreations.
- Persistent quick-capture notification using Android RemoteInput. Submitted text is inserted into the same Room database as in-app notes.
- Notification action creates a versioned JSON backup in app-private storage.
- In-app JSON export through Android's document picker and JSON import with exact title/body duplicate avoidance.
- Import creates new local database IDs and avoids overwriting existing notes with colliding numeric IDs.
- Android 15/16 edge-to-edge window setup.
- Ubuntu build script (including checksum-verified Android CLI tools bootstrap) and GitHub Actions workflow prepared for APK compilation.

## Not yet implemented / not verified
- No APK has been built or installed. This environment has JDK 21 but no Android SDK or Gradle installation, and DNS resolution is unavailable for downloading build dependencies.
- Gradle/Kotlin/Android compilation and device tests have not run.
- Retro modes need dedicated layouts, navigation, typography and interaction treatments rather than only palette/shape changes.
- Notification backup currently writes to app-private storage. In-app export is user-visible; configuring a persisted SAF folder for notification-triggered backups remains to be implemented.
- Backup encryption, automatic scheduled backups, backup listing/management and robust conflict/merge UI remain future work.
- Automatic 30-day trash cleanup, note color labels and large-screen layouts remain future work.
- Accessibility verification, localization and release signing remain future work.

Do not treat this foundation as a release-ready build until the Android build and device tests pass.
