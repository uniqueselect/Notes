# Unique Select Notes 2.4

## Implemented in this source candidate
- Added a dedicated Lock editor action inside the note editor, in addition to the toolbar lock button.
- Editor lock state survives saved-state recreation, blocks Back while locked, opens the credential/biometric gate on return from background, and sets FLAG_SECURE to suppress sensitive Recents snapshots while locked.
- Rotated invalidated Android Keystore write aliases for new attachments. New encrypted attachment files carry their key alias in a versioned header; legacy USNIMG1 files remain readable when their original key is still available.
- Added persistent imported-file history for files imported through note attachments, folder attachments, and the Import File / Import Folder actions.
- Added a visible timer confirmation dialog after the selected timer jobs have successfully been persisted and scheduled.
- Timer countdowns display HH:MM:SS (or days plus HH:MM:SS), and timer scheduling rejects past date/time selections with feedback.
- Retained the ongoing notification-bar countdown for notes and folders with timers; the app refreshes active countdown notifications when resumed.
- Added 7z compression method selection (LZMA2, DEFLATE, BZIP2, COPY) and LZMA2 preset level (0–9).
- Removed CSV from the export implementation, not only the picker.
- Corrected text-export bundle wording and behavior documentation to identify the output as 7z, not ZIP.
- Kept user-provided export filenames, including custom extensions; the selected export format still determines the actual payload.
- Changed single-note and single-folder selection to show a separate contextual action panel beneath the selected card; multi-selection retains the full selection dialog.
- Explicitly set dark/light surface and text colors for Appearance, FAQ and About dialogs.
- Fixed the folder-cover Browse control wrapping into a narrow vertical column by stacking full-width image-picker actions.
- Expanded folder title/subtitle width constraints to prevent narrow vertical text wrapping in folder cards.

## Still incomplete / not claimed as done
- Full Blogger-grade WYSIWYG editor with live rendered editing, media blocks, drag/drop, tables, and complete rich-text controls.
- Native 7z header encryption. Apache Commons Compress `SevenZOutputFile` encrypts archive content but does not expose the 7z encrypted-header option; the current UI still discloses this limitation.
- Device-level verification of timer countdowns and notifications.
- Full compile, APK signing, installation and regression tests.

## Version
- Application version: 2.4
- Version code: 14
