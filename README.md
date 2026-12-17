# Notes

[![Release](https://img.shields.io/github/v/release/uniqueselect/Notes?color=38BDF8&style=flat-square)](https://github.com/uniqueselect/Notes/releases)
[![Android](https://img.shields.io/badge/Android-4.4%E2%80%9317%20(API%2019%E2%80%9337)-3DDC84?style=flat-square)](https://developer.android.com)
[![Offline](https://img.shields.io/badge/Privacy-100%25%20Offline-0F52BA?style=flat-square)](#specifications)
[![License](https://img.shields.io/badge/License-Proprietary%20All%20Rights%20Reserved-red?style=flat-square)](#license)

Offline-first Android **Notes & File Manager** hybrid by **[Unique Select](https://github.com/uniqueselect)** (`com.unique.select.notes`) — single-glance speed, Standard & Private Spaces, edge-to-edge fullscreen UI, and universal Android **4.4–17 (API 19–37)** support.

> [!TIP]
> **Branch & Release Model**
> * **`main`**: Overview README & License only.
> * **`2.7.9`** *(Current)*: `v2.7.9` (`versionCode 35`) source & build script · [Download APK](https://github.com/uniqueselect/Notes/releases/tag/v2.7.9)
> * **`2.7.7`** / **`2.7.6`** / **`2.6.3`** / **`2.6.2`**: Prior version branches preserved separately for clarity.

---

## Core Capabilities

* **One-Glance Minimal Workspace**: Zero-scroll overview + collapsed swipe-up tool desk (`Notes`, `Articles`, `Pinned`, `Folders`, `Files`, `Settings`, `Categories`, `Tags`, `Filter`, `Lock`, `Refresh`, `Actions`) and spacious icon-grid Action Hubs (`Export`, `Discard`, `Delete Note`, `Share`).
* **Standard & Private Spaces + Item Locks**: Isolated PIN, Password, or Biometric locks per Space, Section, Notepad Focus Mode (`Write & Read` or `Read-Only`), and **exclusive per-Note & per-Folder locks** with custom keys, plus dual-space Move & Organize.
* **Hybrid Notes, Articles, Folders & Files**: Import any device file with automatic type grouping, **folder & note covers**, inline/HTML rich editing (`Compose` ↔ `<> HTML`), **Rich Paste w/ Images** or **Plain Paste toggle**, and complete Clipboard/Intent Share.
* **Strict `#` Ordering, Reordering & Pinning**: Unique 1-to-1 numbered count across Notes, Articles, Pinned, Folders, Files, Categories & Tags with swap-on-assign, universal section reordering, exact H:M:S expiry timers, live-count scoped & global search (keyboard-inset aware), and sticky Android Notification pinning.
* **Themes, Opacity & Ambience**: `Dark`, `Ice Blue Frost`, `Liquid Glass` (Refractive), `Black & White`, and `Light` modes with **HEX** tinting, adjustable **surface transparency**, global or per-note scheduled Image, animated **GIF**, Video, and Audio ambience, plus optional workspace see-through behind Notepad.
* **Complete Offline Backup & Export**: Encrypted/unencrypted ZIP & 7z archives (block size, method, level, split volumes), `.pdf`, `.md`, `.html`, `.txt` counts & titles, and zero `INTERNET` permission (`connect-src 'none'`).

---

## Specifications

| Property | Value |
| :--- | :--- |
| **Package ID** | `com.unique.select.notes` |
| **Current Release** | `v2.7.9` (`versionCode 35`) |
| **Android Support** | Android 4.4 KitKat (`minSdk 19`) – Android 17 (`targetSdk 37`) |
| **Storage & Security** | Local IndexedDB + App-Private Encrypted Storage + Keystore Credentials |
| **Download APK** | [`Unique-Select-Notes-v2.7.9.apk`](https://github.com/uniqueselect/Notes/releases/tag/v2.7.9) |
| **License** | [Proprietary Software License (All Rights Reserved)](#license) |

---

## Build From Source (`2.7.9`)

```bash
git clone -b 2.7.9 https://github.com/uniqueselect/Notes.git
cd Notes
bash tools/build-standalone-apk.sh
```

---

## License

```text
PROPRIETARY SOFTWARE LICENSE
ALL RIGHTS RESERVED

Copyright (c) 2026 Unique Select.
All rights reserved.

1. OWNERSHIP

All rights, title and interest in the original software, source code, architecture, original
designs, UI/UX, graphics, documentation and associated materials remain with their respective copyright holders.

2. PUBLICATION

The source code is publicly available for viewing
and inspection purposes only.

Public availability does not constitute permission
to use, reproduce, modify, distribute, sublicense, commercialize or create derivative works.

3. RESTRICTIONS

Without prior written permission from the copyright holder, no person or organization may:

- Copy or reproduce the software.
- Modify or adapt the source code.
- Create derivative applications.
- Reuse or reproduce protected UI/UX designs.
- Redistribute or republish the software.
- Commercialize or sublicense the software.
- Rebrand or present the software as their own.

4. INTELLECTUAL PROPERTY

All applicable copyright, trademark, patent and other intellectual property rights are reserved.

No patent licence or trademark licence is granted under this agreement.

5. PERMISSIONS

Any additional rights must be expressly granted in writing by the copyright holder.

6. NO WARRANTY

The software is provided "AS IS", without warranty of any kind, to the extent permitted by law.
```
