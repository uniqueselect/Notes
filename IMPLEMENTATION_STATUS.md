# Unique Select Notes 2.2 — Implementation Status

| Area | Status |
|---|---|
| Version metadata 2.2 / versionCode 12 | Updated |
| Dark-mode AlertDialog surfaces | Explicit app-theme colors applied to all AlertDialogs; device verification pending |
| Folder cover Browse button | Equal-width controls; no vertical text wrapping |
| Attachment key invalidation | Invalidated alias rotated for new attachments; old encrypted blobs may require reattachment if original key is irrecoverable |
| 7z attachment bundles | Text/Markdown/HTML/PDF exports with attachments now produce standard LZMA2 7z bundles instead of ZIP |
| CSV export option | Removed from export UI; bundle manifest is JSON |
| Custom export filename | User can enter complete output filename, including extension |
| Export format picker | Moved to bottom; search is beneath format cards |
| Timer confirmation | Toast after scheduling |
| On-screen timer countdown | Updates every second on note/folder cards and in editor |
| Notification-bar timer countdown | Android chronometer notification for scheduled notes/folders; existing timers refreshed on app resume |
| Editor lock | Blocks editor dismissal/back until App Lock PIN/password or strong biometrics succeeds; Android Home/Recents cannot be blocked by an ordinary app |
| Assigned number sort explanation | Added to sort menu |
| Full Blogger-grade WYSIWYG editor | Not implemented; composer remains marker-based |
| 7z header encryption | Not implemented; encrypted payload exists, but archive header names are not encrypted |
| Advanced 7z solid-block/compression-level controls | Not implemented |
| Persistent imported-file history independent of note/folder attachments | Not implemented |
| Localization beyond English | Not implemented |
| Runtime database migration, image/cover and 7z interoperability tests | Device testing pending |
| APK build/install verification | Not run: no Gradle installation/wrapper or Android SDK available here |
