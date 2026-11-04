# Unique Select Notes 1.5 — implementation status

This file distinguishes working source changes from UI-only or unverified items. A feature is not marked complete solely because a control is visible.

## Implemented in this source update

- Version code/name changed to `5` / `1.5`; application ID remains `com.unique.select.notes` and Room migration history is retained.
- Room schema advanced to version 7 with migrations 4→5 (draft/folder flags), 5→6 (persistent display order), and 6→7 (expiry metadata and hidden folders).
- Note drafts autosave after a short debounce, flush when the editor closes, and flush on app background. Saved drafts are labeled in the list and can be reopened. Encrypted-folder drafts are encrypted before database persistence using the in-memory folder credential.
- Folder-name drafts autosave and are labeled; tapping a folder draft reopens its creation flow.
- Quick notification title and description are separate RemoteInput actions. The title action starts a new draft; the description action updates the latest quick-capture draft. Pinned-note notification editing also uses separate title and description actions.
- Quick Notes notification uses `setOngoing`, `FLAG_NO_CLEAR`, and `FLAG_ONGOING_EVENT` when Persistent Notification is enabled, is reasserted on app resume, boot, and package replacement, and has a delete-intent re-post path. The Close action is absent.
- Notes and folders have persistent `displayOrder` values. New items receive position 1; assigning a custom number repositions the item and shifts the intervening entries. Numbers are shown as tappable blocks.
- Folder page no longer uses the Manage Folders dialog. Folder cards show counts, Created/Updated timestamp chips, draft status, pin-to-top, timer, backup, share, and delete actions.
- Folder page supports long-press multi-selection, selected-folder JSON backup, text sharing, timers, authenticated bulk deletion, and bulk encryption/conversion of unencrypted folders using a shared PIN/password and per-folder salts.
- Encrypted folder creation supports PIN or password credentials. PIN and password are verified through the same salted credential-hash flow.
- Note editor is an inset rounded dialog (not edge-to-edge full-screen), has separated title/body fields, a reduced formatting toolbar, and bottom actions for Save, Backup, Pin, Hide, Share, Delete, and Cancel.
- Single-note sharing, single-folder sharing, and selected note/folder text sharing use Android Sharesheet.
- Selected note/folder exports use the existing normal or password-protected JSON backup flow. Selected-folder backup includes its folder record and contained notes.
- Note and folder timers can be scheduled for Hide or Delete, individually or for currently selected items. WorkManager unique work is used; Delete moves notes to Trash and deletes a folder with its contained notes. WorkManager persists scheduled work across app restarts/reboots.
- Stop Delete Timers cancels all tagged delete work and clears the corresponding timer metadata after app authentication.
- Folder deletion and bulk-folder deletion require authentication. Bulk note deletion and permanent Trash deletion require authentication; Delete Requires Authentication continues to gate ordinary single-note deletion.
- The active-note count is driven by a continuously collected Room Flow rather than the currently selected page's list, so deletion updates the displayed count.
- Time zone and 12/24-hour controls remain dropdown/chip based; 12-hour is the default.
- About Us is reduced to the product title and separate Developer, Repository, and License blocks. The repository value is intentionally left as “Not configured” until the canonical URL is supplied.
- JSON backup serialization includes draft, ordering, folder authentication method, and timer metadata.

## Partial or platform-dependent

- Persistent notifications rely on Android's ongoing-notification flag. Android notification permission, user-disabled channels, device policy, and OEM System UI behavior remain outside app control. A physical-device test is required to confirm the target device's exact swipe behavior.
- Title and Description are separate notification reply actions. Android does not provide a supported way for an app to force two simultaneous editable text fields to remain visible in the collapsed notification. System UI decides which action buttons are visible there.
- Folder PIN is supported. Biometric unlock for encrypted folders is not implemented; a biometric prompt alone is insufficient because the encrypted folder key must be safely wrapped/released through Android Keystore.
- Timer actions are implemented for single and selected note/folder items. WorkManager timing is subject to Android power-management scheduling and may run later than the selected wall-clock time under Doze. Hidden folders have a dedicated view and unhide action, reached by long-pressing the Hidden bottom-navigation icon.
- The note editor has a lightweight text-marker toolbar and Plain toggle. This is not a WYSIWYG editor, and it does not preserve rich clipboard formatting. Selecting text (including by long-press) and tapping Bold wraps the selection in Markdown markers; there is no automatic long-press context-menu action.
- Note/folder sharing exports plain text through Sharesheet. Rich formatting, attachments, and format-specific multi-share workflows are not implemented.
- Folder multi-selection supports export/share/timers/delete and conversion of selected unencrypted folders to encrypted folders using a shared PIN/password with per-folder salts.
- A basic FAQ dialog and a Language selector are present; only English is currently translated/available.
- Manual numbering reorders the full note/folder list. There is no dedicated drag-and-drop Manage Pinned Notes / Manage Pinned Folders screen.
- About Us uses concise blocks, but no canonical repository URL can be shown until supplied.

## Not yet implemented

- Full WYSIWYG rich-text editing and formatting-preserving clipboard round-tripping.
- A true rich-text document model and automatic long-press context-menu bold action.
- Biometric unlock for encrypted folders backed by a per-folder Android Keystore key.
- Actual language localization for languages beyond English (the Language selector currently exposes English only).
- 7z archive export/import, including protected 7z archives.
- Additional export formats such as Markdown, TXT, HTML, CSV, and PDF.
- Reorderable dedicated management screens for pinned notes and pinned folders.
- A dedicated folder pin-in-notification-bar model and folder notifications.
- Horizontal/list folder presentation toggle from the former Manage Folders dialog.
- Performance profiling/benchmarking with large databases, pagination, and stress testing.
- Complete automated migration/import regression tests and physical-device validation.

## Verification status

- Kotlin parser pass: no Kotlin syntax diagnostics were reported by the standalone compiler invocation. That invocation has no Android/Compose/Room/WorkManager classpath, so its unresolved-symbol/type diagnostics are not an Android compile result.
- XML and GitHub Actions YAML parsing, migration consistency review, and ZIP integrity checks are performed before packaging.
- This environment has JDK 21 but no Android SDK and no Gradle executable/wrapper. A full Gradle Android build cannot be run here. GitHub Actions must pass `:app:testDebugUnitTest :app:assembleDebug` before calling the build verified.
- No physical-device test has been run. Notification rendering, biometric flows, editor insets/IME behavior, WorkManager expiry timing, and backup SAF permissions must be tested on the target device.
