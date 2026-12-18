# Notes

[![Release](https://img.shields.io/github/v/release/uniqueselect/Notes?color=38BDF8&style=flat-square)](https://github.com/uniqueselect/Notes/releases)
[![Android](https://img.shields.io/badge/Android-4.4%E2%80%9317%20(API%2019%E2%80%9337)-3DDC84?style=flat-square)](https://developer.android.com)
[![Offline](https://img.shields.io/badge/Privacy-100%25%20Offline-0F52BA?style=flat-square)](#specifications)
[![License](https://img.shields.io/badge/License-Proprietary%20All%20Rights%20Reserved-red?style=flat-square)](#license)

Offline-first Android **Notes & File Manager** hybrid by **[Unique Select](https://github.com/uniqueselect)** (`com.unique.select.notes`) — single-glance speed, Standard & Private Spaces, Stealth Calculator Disguise, 3 Home Widgets, and universal Android **4.4–17 (API 19–37)** support.

> [!TIP]
> **Branch & Release Model**
> * **`main`**: Overview README & License only.
> * **`2.8.4`** *(Current)*: `v2.8.4` (`versionCode 40`) source & build script · [Download APK](https://github.com/uniqueselect/Notes/releases/tag/v2.8.4)
> * **`2.8.3`** / **`2.8.2`** / **`2.8.1`** / **`2.8.0`** / **`2.7.9`** / **`2.7.7`** / **`2.7.6`** / **`2.6.3`** / **`2.6.2`**: Prior version branches preserved separately for clarity.

---

## Core Capabilities

* **One-Glance Dock, Selection Bar & Pinned Subsection Bar**: Balanced `+ Note`, `+ Article`, `+ Folder`, `+ File`, `+ Import` controls, high-contrast selected states across item actions & multi-select bar, fixed `+` & `⇅` subsection controls across all 7 sections, direct Category/Tag creation, and compact one-glance file creation.
* **Unlimited Floating Drag-and-Drop & Reorder Hub**: Continuous auto-scrolling drag-and-drop with floating rows and sibling displacement, `#`/title search, `Asc #`/`Desc #` sorting, and inline `#` position inputs across Sections, Pinned, Subsections, Categories/Tags & Themes.
* **Theme Studio, UI Sounds & Official AI Map**: Organize, categorize, tag, search & reorder saved themes; customize per-element WebAudio/custom-audio sounds; export `usn-theme-v2.8.4-map.usntheme.json` for custom or AI-crafted themes & import `.usntheme.json`/JSON packs in one tap.
* **Stealth Disguise, Icon Switcher & Home Widgets**: Switch launcher icons (`Calculator`, `Utilities`, `Pad`, or `Hide Icon` w/ `*#*#<code>#*#*` dialer unlock), mask Notes as a working **Calculator** (suppressing all Notes widgets & notifications), and access the workspace via 3 Home Widgets (**Quick Dock**, **Workspace Hub**, **Sticky Pin**).
* **Spaces, Locks, Unified `Files` & Separated Backups**: Per-space/section/notepad/item PIN, Password & Biometric locks, exact-name **Open With** external write-back sync, `Compose` ↔ `<> HTML`, H:M:S expiry timers, Settings/Workspace/Counts backups, and zero `INTERNET` permission.

---

## Specifications

| Property | Value |
| :--- | :--- |
| **Package ID** | `com.unique.select.notes` |
| **Current Release** | `v2.8.4` (`versionCode 40`) |
| **Android Support** | Android 4.4 KitKat (`minSdk 19`) – Android 17 (`targetSdk 37`) |
| **Storage & Security** | Local IndexedDB + App-Private Encrypted Storage + Keystore Credentials |
| **Download APK** | [`Unique-Select-Notes-v2.8.4.apk`](https://github.com/uniqueselect/Notes/releases/tag/v2.8.4) |
| **License** | [Proprietary Software License (All Rights Reserved)](#license) |

---

## Build From Source (`2.8.4`)

```bash
git clone -b 2.8.4 https://github.com/uniqueselect/Notes.git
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
