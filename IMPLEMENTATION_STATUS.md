# v1.8 Implementation Status

## Release identity
- Application ID: `com.unique.select.notes`
- Version: `1.8`
- Version code: `8`
- Room schema: `17`
- Database filename: `inotify.db`
- License: GNU GPL v3.0

## Implemented in source
- Stored assigned-number display in selection and deletion messages.
- Full-screen multi-selection action interface, selected-number list and TXT export.
- Single-selection contextual actions inside note/folder cards.
- Explicit note/folder pin and unpin operations for top and notification placements, including both simultaneously.
- Filter menu for creation windows, pinned items and items with timers; existing sort options remain available for created/updated, alphabetic and numeric ordering.
- A–Z / 0–9 quick-index rails for List mode.
- Folder-level multiple arbitrary file attachments, Room persistence, open/remove UI, backup and restore mapping.
- Add existing saved notes to the currently open folder.
- Move one or multiple selected folder trees from Archive/Trash to root or a selected active parent folder.
- Separate image picker and image attachment status feedback.
- Streaming decryption to a cache file when opening arbitrary file attachments.
- Independent Destructive Timer Lock for Stop Timers.
- Timer information on cards, in the note editor and in pinned notifications.
- Weekday and time-zone-aware 12/24-hour timestamps.
- Dark/light export background blur and compact export screen.
- Language selector restyled to match the time-zone selector.
- Protected-space entry indicator and contextual empty state.
- Folder count pre-aggregation to avoid repeated full-list scans.
- Room migration 16→17 and attachment cleanup.
- Removed the 10,000-note profiling benchmark; no artificial note-count cap is imposed.

## Partially implemented / not implemented
- Notes support one image and one generic file attachment; multiple arbitrary attachments are currently folder-level only.
- Icon mode is a compact horizontal tile strip, not a multi-column file-manager grid. Its contextual action set is smaller than List mode.
- Quick-index rails are List-mode only.
- Filters use predefined creation windows and pinned/timed states. Arbitrary custom date/time ranges are not implemented.
- Folder moves into encrypted destination folders are not supported until safe key-layer transfer is implemented.
- Only English is fully translated.

## Verification status
- Kotlin parser scan: no syntax/parser diagnostics observed; this is not Android type-checking or compilation.
- XML parsing: PASS (5 files).
- Workflow YAML parsing: PASS.
- Room migration 16→17 SQL simulation: PASS.
- Kotlin parser scan: no syntax/parser diagnostics for the changed Kotlin sources; this is not type-checking or compilation.
- ZIP integrity: checked in the delivered archive.
- Android Gradle compile, unit tests, emulator instrumentation tests, APK assembly/signing and physical-device tests: not yet run in this workspace because Android SDK/Gradle are unavailable.

## Update compatibility
The application ID and database filename remain unchanged. The Room migration adds one table and does not intentionally replace existing notes or folders. In-place APK installation also requires the same signing certificate as the installed app; configure the matching keystore in GitHub Actions.
