# Unique Select Notes 2.6

A local-first Android notes and folder application. The launcher label is **Notes**; the in-app product name is **Unique Select Notes**.

## Release identity

- Version: **2.6**
- Version code: **16**
- Application ID: `com.unique.select.notes`
- Room schema version: **17**
- Database filename: `unique.select.notes.db` (one-time guarded migration from `inotify.db`)
- Repository: [uniqueselect/Notes](https://github.com/uniqueselect/Notes)
- License: GNU General Public License v3.0

The package ID is retained. The database filename changes through a guarded one-time migration. An in-place Android update also requires the same signing certificate (or a valid Android signing-key rotation) and a higher version code. Source code cannot recover a signing key used for a previously installed APK.

## v2.6 changes

- Replaces Markdown-marker editing with an HTML-backed WYSIWYG writing surface.
- Supports bold, italic, underline, headings, quotes, bulleted and numbered lists, links, inline photo insertion, and file attachments.
- Converts legacy plain-text and common Markdown-style notes when edited; card previews and TXT/Markdown exports display clean text.
- Removes always-visible note/folder action strips; long-pressing a single item reveals its labeled contextual menu beneath it. Single selected folder files expose Share and Remove actions.
- Preserves the live note/folder countdown, ongoing notification chronometer, and WorkManager expiry actions.

The v2.6 package is source-only in this handoff. It has not passed an Android Gradle build or device regression testing. Native 7z header encryption and the full advanced compression controls remain incomplete.

## v2.4 historical changes

- Adds a dedicated locked-editor control with a credential gate, Back interception, background-return relock and secure Recents snapshots.
- Rotates invalidated Android Keystore write keys for future attachments and versions attachment headers; already-invalidated legacy ciphertext cannot be recovered.
- Adds persistent imported-file history independent of note/folder deletion.
- Adds timer success confirmation, HH:MM:SS countdowns, and notification-bar countdowns for timed notes and folders.
- Adds 7z compression-method and LZMA2 preset controls.
- Removes CSV export completely and uses 7z archives for attachment-inclusive text/document exports.
- Preserves user-specified export filenames and extensions.
- Shows contextual actions below a single selected note/folder; multi-selection retains the full action dialog.
- Explicitly applies dark/light colors to Appearance, FAQ and About dialogs.

Known limitations: native 7z header encryption and the full range of advanced compression controls remain incomplete. The v2.6 WYSIWYG source candidate has not yet passed an Android build or device regression test.

## v2.0 changes

- Fixed the Light/Dark switch direction and active-mode appearance UI.
- Added the supplied brand logo lockups to About Us.
- Migrates the Room database file name to `unique.select.notes.db` after a guarded WAL checkpoint.
- Added Android Photo Picker and Storage Access Framework image-selection paths for note images and folder covers; modern Android uses `ImageDecoder` for image decoding.
- Fixed attachment-only draft persistence and expanded the Blogger-inspired note editor.
- Icons mode uses Play Store-inspired full-width image rows; Horizontal mode uses a two-column Google Keep-inspired staggered grid.
- Added searchable export-format cards to the full-screen long-press actions for notes/folders, selection/back handling, file selection/share/remove, and contextual three-way pin toggles.
- Protected exports now use a standard AES-256 7z archive with a single generic JSON payload entry and LZMA2 compression.
- TXT, Markdown, HTML and PDF exports are 7z bundles by default, preserving note images, folder covers, note files and folder files alongside the chosen document.

See `RELEASE_NOTES_v2.0.md` and `IMPLEMENTATION_STATUS.md` for remaining limitations and verification state.

## Historical v1.8 changes

- Single-selection actions now appear inside the selected list card, below its content. Multi-selection uses a confirmation check control and a full-screen, dimmed/blurred action surface.
- Selected note/folder numbers are read from stored assigned positions, shown in ascending order, and included in delete confirmations. The selection surface can save the selected number list as TXT.
- Multi-selection actions include independent Pin top / Unpin top, Pin notification / Unpin notification, and Pin both / Unpin both actions.
- Added Filter controls for creation date ranges, pinned items and timed items. Existing sort modes handle created/updated date, title alphabetic and numeric ordering.
- Added draggable 0–9 and A–Z quick-index rails in List display mode.
- Added folder file attachments using a dedicated Room table. Multiple arbitrary files can be attached to folders, opened, removed, and included in JSON/7z backup and restore. Existing saved notes can be selected and moved into the current folder.
- Changed image attachment to a separate image-only document picker, with URI permission persistence, image normalization, preview and status feedback.
- Added streaming decryption to cache files when opening large file attachments to reduce heap pressure.
- Added Room migration 16→17 for folder attachments. Existing notes, folders, identifiers and prior attachment metadata are retained.
- Stop Timers authenticates using Destructive Timer Lock independently of App Lock and Hidden Lock.
- Timer information is shown in note/folder cards, the note editor and pinned note/folder notifications.
- Timestamps include weekday and use the selected time zone and 12/24-hour format.
- Reworked selection menus, pin/unpin options, Delete All placement, Display label, language selector and export dialog sizing. Export background blur now has separate light/dark dimming.
- Protected spaces show an animated unlocked-state indicator and a contextual empty-state message.
- Folder counts are pre-aggregated rather than recalculated by scanning the notes list for every card.
- Removed the 10,000-note profiling benchmark. There is no fixed note-count cap; practical capacity is bounded by device storage, memory, database performance and operating-system limits.

## Backup format notes

- Normal 7z is a standard 7z archive containing the app's JSON backup, including folder attachments.
- Password-protected 7z is a standard 7z archive using native AES-256 content encryption and LZMA2 compression. The archive contains one generic JSON payload entry, so note and folder names remain inside the encrypted payload; the outer 7z header and generic entry name are not encrypted.
- Legacy app-encrypted JSON and `.7z.enc` files remain accepted by the restore path for compatibility; new protected exports use standard AES-256 7z.
- JSON and 7z preserve binary note and folder attachments. TXT, Markdown, HTML and PDF are packaged as standard 7z bundles by default, containing the chosen document plus original note images, folder covers, note files and folder files. Users can explicitly turn off the attachment bundle to export a plain document.
- PDF/HTML/TXT/Markdown are export formats; they are not importable. Restore accepts JSON, standard 7z and legacy app-encrypted backup envelopes.
- A protected export's outer archive password is separate from individual note/folder PINs or passwords. Biometric Keystore keys cannot be transferred to another Android installation; re-enroll biometrics after restoring.

## Known limitations / not fully implemented

- Each note currently supports one image and one general file attachment. Multiple arbitrary attachments are supported at folder level, not yet as a collection on an individual note.
- Icons mode uses Play Store-inspired full-width rows with a thumbnail, title, description and metadata. Horizontal mode uses a two-column staggered grid inspired by Google Keep.
- Moving a folder into an encrypted destination folder is intentionally unavailable until folder key-layer transfer is implemented and tested. Root and nested unencrypted folder destinations are supported.
- A–Z / 0–9 quick-navigation rails are available across List, Horizontal and Icons modes.
- Custom date/time filtering is available with date and hour/minute selection.
- Only English UI strings are currently translated.
- The Blogger-inspired editor uses stored Markdown/HTML markers; it is not a complete visual rich-text/WYSIWYG engine.
- The full-screen export chooser searches export formats and launches the selected export for notes/folders. A searchable in-app index of every previously imported file by extension is not yet implemented; folder-file long-press currently offers Share and Remove.
- The 7z writer does not encrypt the archive header. It uses one generic JSON entry name, while actual note/folder names and data remain inside the AES-encrypted payload. Advanced compression/solid-block configuration is not yet user-selectable.
- Timer execution and notification visibility remain subject to Android Doze and OEM background restrictions.

## Build and verification

Run **Build Unique Select Notes APK** in GitHub Actions. The workflow runs unit tests, builds a debug APK and runs Android emulator instrumentation tests.

For stable in-place updates, configure the same signing keystore used for the installed APK as repository secrets:

- `ANDROID_KEYSTORE_BASE64`
- `ANDROID_KEYSTORE_PASSWORD`
- `ANDROID_KEY_ALIAS`
- `ANDROID_KEY_PASSWORD`

The workflow uses the configured key for both debug and release builds. Without the secrets, the ephemeral GitHub runner's debug keystore is not stable between runs and the resulting APK may not update an APK installed from a previous workflow run.

The current 2.0 working source has not yet been compiled in this workspace because no Android SDK/Gradle installation is available. GitHub Actions must pass before calling the APK build verified.

## License

GNU GPL v3.0. See `LICENSE`.


## Version 2.2

See [RELEASE_NOTES_v2.2.md](RELEASE_NOTES_v2.2.md) and [IMPLEMENTATION_STATUS.md](IMPLEMENTATION_STATUS.md) for the v2.2 changes and verification status.


## Version 2.2

See `RELEASE_NOTES_v2.2.md`, `IMPLEMENTATION_STATUS.md`, and `V2.2_BUILD_LOG.md` for changes and remaining validation work.


## Version 2.6 editor update

- Replaced Markdown-marker insertion with an HTML-backed, contenteditable WYSIWYG editor. Formatting is rendered while editing; saved note content no longer contains visible `**`, `*`, `~~`, or list-prefix formatting syntax.
- Existing plain-text and common Markdown-style notes are normalized to rich HTML when opened for editing.
- Added bold, italic, underline, headings, quote, bulleted/numbered lists, links, inline photo insertion, and file controls.
- Note and folder card action icons are hidden until a single item is selected; a labeled contextual action strip then appears beneath the selected item. Single selected folder files expose Share and Remove actions beneath the row.
- Countdown timer remains on note/folder cards and in the ongoing notification chronometer; expiry processing remains delegated to WorkManager. Device verification is still required.

The WYSIWYG surface uses Android WebView contenteditable. The v2.6 source has not been built or run on a device in this environment; no APK or published GitHub release is claimed.
