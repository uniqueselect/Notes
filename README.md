# Notes

[![Release](https://img.shields.io/github/v/release/uniqueselect/Notes?color=38BDF8&style=flat-square)](https://github.com/uniqueselect/Notes/releases)
[![Android](https://img.shields.io/badge/Android-4.4%E2%80%9317%20(API%2019%E2%80%9337)-3DDC84?style=flat-square)](https://developer.android.com)
[![Offline](https://img.shields.io/badge/Privacy-100%25%20Offline-0F52BA?style=flat-square)](#specifications)
[![License](https://img.shields.io/badge/License-Proprietary%20All%20Rights%20Reserved-red?style=flat-square)](#license)

Offline-first Android **Notes & File Manager** hybrid by **[Unique Select](https://github.com/uniqueselect)** (`com.unique.select.notes`) — single-glance speed, Standard & Private Spaces, edge-to-edge fullscreen UI, and universal Android **4.4–17 (API 19–37)** support.

> [!TIP]
> **Branch & Release Model**
> * **`main`**: Overview README & License only.
> * **`2.8.0`** *(Current)*: `v2.8.0` (`versionCode 36`) source & build script · [Download APK](https://github.com/uniqueselect/Notes/releases/tag/v2.8.0)
> * **`2.7.9`** / **`2.7.7`** / **`2.7.6`** / **`2.6.3`** / **`2.6.2`**: Prior version branches preserved separately for clarity.

---

## Core Capabilities

* **One-Glance Workspace & Universal `+ Create / Import`**: Collapsed swipe-up drawer, cross-section Create/Import hub (`Notes`, `Articles`, `Pinned`, `Folders`, `Files`, `Categories`, `Tags`), any-format file creation (`.txt`, `.md`, `.html`, `.json`, `.csv`, etc.), and Storage/SD directory or external Share (`SEND`/`SEND_MULTIPLE`) import.
* **Unified `Files` Section, Subsections & Nested Subfolders**: View every standalone file, folder file, and note asset/cover together with origin badges (`From: ...`), organize sections into reorderable **Subsections** or keep items at **Root**, and create/move notes, files, or folders across deep nested **Subfolders**.
* **Cross-Section Multi-Select, Merge & Scoped Export**: Persist selections across tabs to batch-move/pin/lock, **Merge** 2+ Notes, Articles, or Folders in Ascending or Descending order, or export archives per **Specific Section** / entire workspace.
* **Standard & Private Spaces + Item Locks**: Isolated PIN, Password, or Biometric locks per Space, Section, Notepad (`Write & Read` or `Read-Only`), and exclusive **per-Note & per-Folder** locks, plus dual-space Move & Organize.
* **Strict `#` Ordering, Pinning, Timers & Search**: Unique `#` counts with swap-on-assign across all items, section & subsection reordering, exact H:M:S expiry timers, live-count scoped/global search, and sticky Android Notification pinning.
* **Themes, Opacity, Editor & Offline Backup**: `Dark`, `Ice Blue Frost`, `Liquid Glass`, `Black & White`, and `Light` themes w/ HEX accent & transparency sliders, per-note/global Image/GIF/Video/Song ambience, `Compose` ↔ `<> HTML` & Rich Paste w/ images, encrypted ZIP/7z export, `.pdf`/`.md`/`.txt`, and zero `INTERNET` permission.

---

## Specifications

| Property | Value |
| :--- | :--- |
| **Package ID** | `com.unique.select.notes` |
| **Current Release** | `v2.8.0` (`versionCode 36`) |
| **Android Support** | Android 4.4 KitKat (`minSdk 19`) – Android 17 (`targetSdk 37`) |
| **Storage & Security** | Local IndexedDB + App-Private Encrypted Storage + Keystore Credentials |
| **Download APK** | [`Unique-Select-Notes-v2.8.0.apk`](https://github.com/uniqueselect/Notes/releases/tag/v2.8.0) |
| **License** | [Proprietary Software License (All Rights Reserved)](#license) |

---

## Build From Source (`2.8.0`)

```bash
git clone -b 2.8.0 https://github.com/uniqueselect/Notes.git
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
