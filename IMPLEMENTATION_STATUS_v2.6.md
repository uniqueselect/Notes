# v2.6 implementation status

| Requirement | Source status | Runtime verification |
|---|---|---|
| Remove Markdown marker formatting from editing | Replaced with HTML WYSIWYG contenteditable editor | Not device-tested |
| Blogger-like limited formatting toolbar | Bold, italic, underline, heading, quote, lists, links, inline photo insertion, file | Not device-tested |
| Plain white full-screen editor with margins | Retained full-screen white dialog surface and 16dp content margins | Not device-tested |
| Hide card action icon strips | Standard note/folder card actions now appear only after single selection | Not device-tested |
| Single selected note/folder full labeled menu below item | Added labeled horizontal contextual action strips | Not device-tested |
| Single selected folder file menu | Added Share and Remove beneath selected file | Not device-tested |
| Countdown on note/folder | Existing live countdown preserved | Not device-tested |
| Notification countdown | Existing ongoing chronometer preserved; requires notification permission | Not device-tested |
| Expiry action at zero | Existing WorkManager worker preserved | Not device-tested |
| 7z header encryption | Not implemented | Not tested |
| Full advanced 7z controls | Partially implemented in v2.4; still incomplete | Not tested |
| APK build / signed release | Not produced | Not tested |

Important: rich note body data is now HTML. Existing plain-text/legacy Markdown content is normalized on edit. JSON/7z backup retains the stored content; TXT/Markdown export uses plain text; HTML export preserves rich formatting.
