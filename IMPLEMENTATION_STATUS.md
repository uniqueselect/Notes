# Unique Select Notes 1.2 — implementation status

## Implemented in source
- Branding: Unique Select Notes; existing application ID retained for upgrade compatibility.
- Existing Notes / Hidden / Archive / Trash layout retained.
- Light and Dark theme modes only; neutral charcoal, grey and pale-lavender/slate palette derived from supplied screenshots.
- Settings icon beside Appearance and Backup; Settings contains App Lock, Hidden Lock, Backup and Restore, backup-folder selection and About Us entry.
- PIN/password PBKDF2-HMAC-SHA256 credential hashing; AndroidX BiometricPrompt integration.
- Quick-capture notification actions: New Note, Backup All, Close.
- Separate notification-launched note editor with title and description.
- Per-pinned-note notifications with Edit, Unpin, Backup This Note, Backup All and Remove actions.
- Normal JSON backup; password-protected AES-256-GCM backup with PBKDF2-HMAC-SHA256.
- Android folder picker for saved and different backup destinations.
- Restore flow recognizes normal and encrypted backup files and requests the password for encrypted files.

## Not yet verified / known limitations
- No Gradle/Android SDK build was run in this environment; GitHub Actions is the first authoritative compilation check.
- No physical-device test has been run.
- App-lock and hidden-lock flows need device testing, especially lifecycle/re-entry and biometric cancellation/fallback.
- Quick-capture and pinned notifications need testing across Android versions and OEM notification policies. Android may limit how many notifications remain visible.
- Backup-folder permissions and SAF provider compatibility need testing with local storage and cloud document providers.
- Database upgrade from the earlier 0.1.x release needs explicit migration testing; the existing database filename and schema are retained, but upgrade compatibility still needs a device test with a real 0.1.x installation. Back up important notes before installing a test build.
- About Us currently has generic project details. The canonical repository URL was not included in the provided source package and must be supplied before release.
- App lock currently uses local PBKDF2 credential hashes and BiometricPrompt; it gates the main app and notification-launched editor/backup/restore activities. Automatic re-lock on every background/foreground transition, recovery and lockout policy are not yet implemented; independent security review is required. BiometricPrompt may offer device-credential fallback depending on device configuration.

## Release gate
Do not label this production-ready until CI compiles, migration is implemented and tested, backup/restore tests pass, and all security/notification flows have been tested on a physical device.
