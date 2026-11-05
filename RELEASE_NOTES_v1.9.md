# Unique Select Notes v1.9 — Release Notes

## Implemented in source
- Moved Filter from the Sort row to the home action rail, before Pinned.
- Added custom date/time filtering with date and time picker controls and timezone-aware inclusive bounds.
- Restricted the protected-space banner to protected pages only.
- Kept saved and draft counts visible, including the zero-draft state.
- Added a database regression test proving active saved notes, note drafts, saved folders and folder drafts remain observable through Room flows.
- Refactored the note editor toward a Blogger-style composition layout: title/save header, formatting toolbar (bold, italic, underline, heading, list, link), image picker, file picker and autosave.
- Switched image selection to AndroidX Photo Picker (`PickVisualMedia`) with document-picker fallback.
- Refactored folder cover selection to import the image into app storage and persist the resulting cover path on the main thread.
- Added a two-column lazy image-led grid for Icons display, including note images, folder covers, titles and descriptions.
- Added numeric/alphabetic quick-jump rails for List, Horizontal and Icons note/folder lists.
- Added a Light/Dark appearance switch with sun and moon icons.
- Language setting now opens the searchable language selector.
- Added attachment metadata to TXT, Markdown, HTML, CSV and PDF text exports. Full binary payloads remain in JSON/7z backups.
- Clarified protected backup encryption and full-backup coverage in the export screen.
- Added APK signing-certificate fingerprint output to the CI workflow.
- Version updated to 1.9 / versionCode 9. Application ID and Room schema remain unchanged.

## Known limitations
- The editor formatting toolbar inserts Markdown/HTML markers into the note body; it is not a full WYSIWYG rich-text engine and does not reproduce Blogger's full editor.
- Notes still support one image and one general file attachment each. Folder attachments support multiple files.
- Horizontal mode remains a wide-card horizontal carousel, not a Google Keep-style masonry grid.
- Icons mode is a two-column image-led grid, not the exact single-row Play Store layout.
- Quick-jump rails are added to List, Horizontal and Icons modes, but some nested folder-only subviews may still use their own horizontal strip.
- English is the only fully translated language.
- TXT/Markdown/HTML/CSV/PDF exports include attachment references/metadata, not the binary attachment payload. JSON and 7z full backups preserve binary data.
- Protected `.usn` and `.7z.enc` files use an app-specific AES-256-GCM envelope (PBKDF2-HMAC-SHA256, 310,000 iterations). Generic file managers cannot prompt for or decrypt this envelope; restore it through the app. The protected 7z is not a standard 7z AES archive.
- The app update can only install over an existing copy if the signing certificate matches (or Android accepts a valid proof-of-rotation). The workflow now reports the APK certificate fingerprint, but cannot recover an unknown signing key.
- No APK build, emulator test or physical-device test has been completed in this environment.

## Compatibility
- `applicationId`: `com.unique.select.notes`
- Database file: `inotify.db`
- Room schema: 17 (no database schema change in this release)
- Version code: 9
