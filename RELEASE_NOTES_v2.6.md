# Unique Select Notes v2.6

## Editor
- Replaced Markdown marker insertion with a true rendered WYSIWYG editor based on an HTML contenteditable surface.
- Added bold, italic, underline, heading, quote, bulleted list, numbered list, link, inline photo insertion, and file actions.
- Legacy plain-text and common Markdown-style content is normalized when opened for editing.
- Rich content is stored as HTML; note cards display a plain-text preview and TXT/Markdown exports emit readable text. HTML export retains formatted content.

## Selection actions
- Removed always-visible per-card action icon strips from standard note and folder cards.
- Long-press selection of one note or folder reveals a labeled contextual action strip beneath it.
- A single selected folder attachment reveals Share and Remove actions beneath the file row. Multi-selection continues to use the existing selection action dialog.

## Timers
- Preserved the live countdown on notes/folders, ongoing notification countdown chronometer, and WorkManager expiry actions.
- Requires notification permission for the notification-shade countdown; actual background execution must be verified on a device.

## Verification limits
- Source package only. Android Gradle build, APK assembly/signing, installation, UI interaction, notification permission behavior, and real expiry execution were not verified in this environment.
- 7z header encryption, full advanced compression controls, and a full Blogger-grade feature set beyond the included formatting controls remain outstanding from earlier requirements.
