# Unique Select Notes

An open-source Android notes application. Version 1.2 is a feature-development build based on the existing iNotify 0.1.x codebase. The application ID remains `com.inotify.notes` so an installed earlier build can be upgraded without changing its package identity.

## Current v1.2 implementation

- Existing four-destination layout retained: Notes, Hidden, Archive and Trash.
- Application branding changed to **Unique Select Notes**.
- Light and Dark appearance modes; removed the Android-era appearance presets.
- Settings entry with independent App Lock and Hidden Lock switches.
- PIN/password credentials are stored as PBKDF2-HMAC-SHA256 hashes; biometric authentication uses AndroidX BiometricPrompt.
- Quick-capture notification with New Note, Backup All and Close actions.
- Quick-note screen launched from the notification supports title and description without opening the main screen.
- Pinned notes receive individual notifications with Edit, Unpin, Backup This Note, Backup All and Remove actions.
- JSON normal backups and AES-256-GCM password-protected backups using PBKDF2-HMAC-SHA256 key derivation.
- Android Storage Access Framework folder selection for a remembered backup folder or a different destination.
- Restore supports normal and password-protected backup files.

## Build

Use GitHub Actions (`.github/workflows/android.yml`) or follow [BUILD_ON_ANDROID.md](BUILD_ON_ANDROID.md). The debug APK is produced at `app/build/outputs/apk/debug/app-debug.apk`.

## Important status

This is an initial v1.2 implementation, not yet verified by a successful Android build or device test in this environment. Run GitHub Actions and share the complete build log if it fails. Authentication, notification behaviour, folder permissions, backup/restore and database migration must be tested on a physical device before treating this build as release-ready.

## License

GPL-3.0. See [LICENSE](LICENSE).

## Source repository

Add the canonical GitHub repository URL here before publishing the About Us screen. The repository URL was not present in the source package supplied for this iteration, so no URL has been guessed.
