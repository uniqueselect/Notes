# v1.9 Implementation Status

| Requirement | Status |
|---|---|
| Filter placement before Pinned | Implemented |
| Exact date and time filter | Implemented (created-at range) |
| Protected banner only in protected pages | Implemented |
| Saved/draft count visibility | Improved; Room regression test added |
| Blogger-inspired editor layout | Partially implemented |
| Blogger-style rich-text/WYSIWYG engine | Not implemented; toolbar uses Markdown/HTML markers |
| Image attachment picker | Switched to AndroidX Photo Picker; device test pending |
| Folder cover image picker | Refactored; device test pending |
| Keep-style Horizontal masonry | Not implemented; current mode remains a horizontal card carousel |
| Play Store-style Icons row layout | Partially implemented; current mode is an image-led two-column grid |
| Numeric/alphabetic quick-jump | Implemented for primary List/Horizontal/Icons views |
| English-only localization limitation | Not resolved |
| Text exports include attachment metadata | Implemented |
| Text exports embed all binary attachment payloads | Not implemented |
| JSON/7z full backup includes all item states and binary attachments | Existing source path retained |
| Password-protected file-manager-compatible 7z AES archive | Not implemented; current format is app-specific AES-256-GCM envelope |
| Light/Dark switch with icons | Implemented |
| Update certificate diagnostics | CI workflow prints certificate fingerprint |
| Install-over-existing guarantee | Cannot be guaranteed without the exact existing signing key |

A source-level implementation is not a build-verified or device-verified release.
