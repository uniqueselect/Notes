# Unique Select Notes 1.8 — Release Notes

## New features
- Full-screen multi-selection action surface with selected-number list and TXT export.
- A–Z and 0–9 quick-index rails for List mode.
- Folder-level multi-file attachments with JSON/7z backup and restore support.
- Add existing saved notes to a folder.
- Move multiple selected folder trees from Archive/Trash to a chosen active parent or root.
- Filter by creation window, pinned state and timer state.
- Independent Pin/Unpin actions for top and notification placement, including both at once.

## Fixes and improvements
- Deletion prompts use stored assigned numbers rather than list indexes.
- Stop Timers uses Destructive Timer Lock only.
- Image attachment uses a separate image picker and provides status feedback.
- Large file opening uses streaming decryption.
- Timer details appear in cards, editor and pinned notifications.
- Weekday and 12/24-hour timestamp formatting is consistent.
- Folder count aggregation reduces repeated list scans.
- Export dialog is compact and theme-aware; dark mode receives dark blur/dimming.
- Protected spaces have an animated unlocked-state indicator.
- Room migration 16→17 adds folder attachment metadata without replacing existing records.

## Release identity
- Version: 1.8
- Version code: 8
- Application ID: `com.unique.select.notes`
- Room schema: 17

## Known limitations
- Notes still support one image and one general file; folder-level attachments support multiple arbitrary files.
- Icon mode is not yet a multi-column grid and has fewer contextual actions than List mode.
- Folder moves into encrypted destination folders are not yet supported.
- Quick-index rails are available only in List mode.
- Filters are predefined rather than arbitrary date/time ranges.
- English is the only fully translated UI language.
- Build, emulator and physical-device verification are pending.
