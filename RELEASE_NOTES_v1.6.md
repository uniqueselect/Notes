# Unique Select Notes 1.6

## Highlights

- PIN/password/biometric protection for notes and folders, including encrypted note drafts.
- Separate protected Notes and protected Folders views through double-tap navigation.
- Nested folders with subfolder creation, parent navigation and recursive folder lifecycle operations.
- Numbering normalization, custom sparse numbering and independent drag-to-reorder pinned notes/folders.
- Independent title and description quick-capture notification actions.
- Timer actions for Save, Hide, Archive, Trash and permanent deletion.
- 1280×720 note/folder image attachments with image-inclusive JSON backups.
- Normal 7z archives, app-encrypted `.7z.enc` archives, and JSON/TXT/Markdown/HTML/CSV/PDF export.
- Database indexes and a 10,000-note instrumentation profiling test.

## Known limitations

- Image files and folder cover images are not encrypted at rest for protected items.
- Password-protected `.7z.enc` archives must be restored in this app; they are not native 7z AES archives.
- PDF/HTML/TXT/Markdown/CSV are export-only; restore accepts JSON and the app's 7z formats.
- Sharing is text-based; image/rich-format/recursive-folder sharing is incomplete.
- English is the only complete localization.
- Notification collapsed rendering and ongoing behavior remain subject to Android System UI and OEM restrictions.
- APK build and device behavior are not verified until GitHub Actions and physical-device tests pass.
