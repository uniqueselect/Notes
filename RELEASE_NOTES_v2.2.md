# Unique Select Notes 2.2

## Fixes and implementations
- Version 2.2 / version code 12.
- Fixed folder-cover picker button widths.
- Applied explicit theme-aware surfaces to AlertDialogs.
- Added custom export filename input, including extension.
- Removed CSV from visible export formats.
- Moved export format cards to the bottom of the export panel, with search beneath.
- Replaced attachment-inclusive TXT/Markdown/HTML/PDF ZIP bundles with standard LZMA2 7z archives and a JSON manifest.
- Added invalidated Android Keystore key recovery for future attachment writes without deleting old encrypted files.
- Added timer confirmation, per-second on-screen countdowns, and Android notification chronometer countdowns.
- Refreshes existing timer countdown notifications when the app resumes.
- Added editor lock with App Lock PIN/password and strong biometric verification.
- Added Assigned number sort explanation.

## Limitations and safety notes
- Ordinary Android apps cannot block Home, Recents, or app switching. Editor Lock blocks in-app dismissal/back and requires authentication when returning to the editor; it is not kiosk mode.
- If Android permanently invalidated the old attachment key, prior encrypted attachment data may be unrecoverable. Original encrypted files are retained; affected attachments may need to be re-added.
- Timer notifications require notification permission; WorkManager may run the expiry action slightly after zero under OS background scheduling.
- 7z header encryption and advanced compression controls remain incomplete.
- The composer is still marker-based, not a complete WYSIWYG Blogger editor.
- Imported-file browser indexes existing note/folder attachments, not a persistent history of all device imports.
- English remains the only fully translated language.
- Gradle build, instrumentation, migrations, runtime attachment tests, and 7z interoperability are not certified in this environment.
