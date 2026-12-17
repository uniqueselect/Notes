# Notes

[![Release](https://img.shields.io/github/v/release/uniqueselect/Notes?color=38BDF8&style=flat-square)](https://github.com/uniqueselect/Notes/releases)
[![Android](https://img.shields.io/badge/Android-4.4%E2%80%9317%20(API%2019%E2%80%9337)-3DDC84?style=flat-square)](https://developer.android.com)
[![Offline](https://img.shields.io/badge/Privacy-100%25%20Offline-0F52BA?style=flat-square)](#specifications)
[![License](https://img.shields.io/badge/License-Proprietary%20All%20Rights%20Reserved-red?style=flat-square)](#license)

Offline-first Android **Notes & File Manager** hybrid by **[Unique Select](https://github.com/uniqueselect)** (`com.unique.select.notes`) — single-glance speed, Standard & Private Spaces, edge-to-edge fullscreen UI, and universal Android **4.4–17 (API 19–37)** support.

> [!TIP]
> **Branch & Release Model**
> * **`main`**: Overview README & License only.
> * **`2.7.6`** *(Current)*: `v2.7.6` (`versionCode 32`) source & build script · [Download APK](https://github.com/uniqueselect/Notes/releases/tag/v2.7.6)
> * **`2.6.3`** / **`2.6.2`**: Prior version branches preserved separately for clarity.

---

## Core Capabilities

* **One-Glance Workspace**: Zero-scroll overview + collapsed swipe-up tool desk (`Notes`, `Articles`, `Pinned`, `Folders`, `Files`, `Settings`, `Categories`, `Tags`, `Filter`, `Lock`, `Refresh`, `Actions`).
* **Standard & Private Spaces**: Isolated PIN, Password, or Biometric locks per Space, Section, and Notepad Focus Mode (`Write & Read` or `Read-Only`), plus dual-space Move & Organize.
* **Hybrid Notes, Articles & Files**: Import any device file with automatic type grouping (`Images`, `Videos`, `Docs`, `Archives`, `Audio`, `Other`), inline/cover images & videos with layout controls, and rich Clipboard/Intent Share.
* **Unique `#` Ordering & Filters**: Strict 1-to-1 numbered count per Space with instant swap-on-assign, Drafts/Hidden/Archive/Trash status filters inside both main views and `Pinned`, exact H:M:S expiry timers, global & scoped search, and Category/Tag dropdown management.
* **Notification Bar Integration**: Save titled quick notes from the notification shade and pin multiple sticky note cards.
* **Adaptive Themes & Ambience**: `Dark`, `Ice Blue Frost`, `Liquid Glass`, and `Light` themes tinted dynamically with any custom **HEX** color, plus global or per-note scheduled image/video/audio ambience.
* **Complete Offline Backup & Export**: Encrypted/unencrypted ZIP & 7z archives (block size, method, level, split volumes), `.pdf`, `.md`, `.html`, `.txt` counts & titles, and zero `INTERNET` permission (`connect-src 'none'`).

---

## Specifications

| Property | Value |
| :--- | :--- |
| **Package ID** | `com.unique.select.notes` |
| **Current Release** | `v2.7.6` (`versionCode 32`) |
| **Android Support** | Android 4.4 KitKat (`minSdk 19`) – Android 17 (`targetSdk 37`) |
| **Storage & Security** | Local IndexedDB + App-Private Encrypted Storage + Keystore Credentials |
| **Download APK** | [`Unique-Select-Notes-v2.7.6.apk`](https://github.com/uniqueselect/Notes/releases/tag/v2.7.6) |
| **License** | [Proprietary Software License (All Rights Reserved)](#license) |

---

## Build From Source (`2.7.6`)

```bash
git clone -b 2.7.6 https://github.com/uniqueselect/Notes.git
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
