# Unique Select Notes 2.4 — Implementation Status

| Requirement | Status |
|---|---|
| Dedicated Lock editor control inside notepad | Implemented in source; runtime verification pending |
| Prevent Back dismissal while editor locked | Implemented in source; runtime verification pending |
| Re-lock prompt on app background/return | Implemented in source; runtime verification pending |
| Protect Recents snapshots while editor locked | Implemented in source using `FLAG_SECURE`; device verification pending |
| Recover from invalidated Android Keystore write key | Implemented for new writes by rotating to a new alias and versioning file headers |
| Read existing USNIMG1 attachments | Supported only while the original legacy key remains valid; invalidated ciphertext cannot be cryptographically recovered |
| Persistent imported-file history | Implemented with bounded persistent metadata (up to 500 entries) for files imported through supported attachment/import paths |
| Timer confirmation | Implemented after all selected scheduling operations report success |
| Live timer countdown in note/folder cards | Implemented as HH:MM:SS / days + HH:MM:SS; device verification pending |
| Notification-bar timer countdown | Existing chronometer notification retained and refreshed on app resume; device verification pending |
| Expiry action at zero | Existing WorkManager expiry worker retained; device verification pending |
| 7z compression method selection | Implemented: LZMA2, DEFLATE, BZIP2, COPY |
| LZMA2 preset | Implemented: 0–9 |
| 7z header encryption | NOT implemented; library limitation |
| Full Blogger-grade WYSIWYG editor | NOT implemented; editor remains Markdown/plain-text oriented |
| CSV export | Removed from implementation and UI |
| Custom export filename and extension | Supported; extension is preserved, selected format determines actual content |
| Single-item contextual action panel | Implemented in source; device verification pending |
| Dark surfaces in Appearance / FAQ / About | Explicit dark/light colors applied; device verification pending |
| Folder cover Browse button vertical wrapping | Replaced cramped side-by-side buttons with stacked full-width actions |
| Folder title vertical wrapping | Added explicit full-width text constraints; device verification pending |
| Full Android/Kotlin build and device regression | Not run in this environment |
