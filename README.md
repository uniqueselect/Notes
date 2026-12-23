# Notes

[![Release](https://img.shields.io/github/v/release/uniqueselect/Notes?color=38BDF8&style=flat-square)](https://github.com/uniqueselect/Notes/releases)
[![Android](https://img.shields.io/badge/Android-4.4%E2%80%9317%20(API%2019%E2%80%9337)-3DDC84?style=flat-square)](https://developer.android.com)
[![Offline](https://img.shields.io/badge/Privacy-100%25%20Offline-0F52BA?style=flat-square)](#specifications)
[![License](https://img.shields.io/badge/License-Proprietary%20All%20Rights%20Reserved-red?style=flat-square)](#license)

Offline-first Android **Notes & Files +** workspace by **[Unique Select](https://github.com/uniqueselect)** (`com.unique.select.notes`) across Android **4.4–17 (API 19–37)** with zero network permissions.

> [!TIP]
> **Branch & Release Model**
> * **`main`**: Overview README & License only.
> * **`3.0.5`** *(Latest)*: `v3.0.5` (`versionCode 61`) source & build script · [Download APK](https://github.com/uniqueselect/Notes/releases/tag/v3.0.5)
> * **Prior Versions**: `3.0.4` · `3.0.3` · `3.0.2` · `3.0.1` · `2.9.8` · `2.9.7` · `2.9.6` · `2.9.5` · `2.9.4` · `2.9.3` · `2.9.2` · `2.9.1` · `2.9.0` · `2.8.9` · `2.8.8` · `2.8.7` · `2.8.6` · `2.8.5` · `2.8.4` · `2.8.3` · `2.8.2` · `2.8.1` · `2.8.0` · `2.7.9` · `2.7.7` · `2.7.6` · `2.6.3` · `2.6.2` (isolated branches).

---

## Core Capabilities

* **Scoped `#1` Numbering & Sort**: Independent `#1..#N` counts for Root Folders, nested Subfolders, Root Files, per-Folder Files, and `Files +` directories/files with non-jumbling `count_asc` / `count_desc` sorting and automatic next-number promotion.
* **Files +, Direct Queue & Live Progress**: Double-tap **Files** for **Files +** / **Private Files +** (Internal, SD & OTG), queue **Copy**, **Move**, and direct **Extract To...** tasks in **Clipboard**, run **Extract Here** or **Save Here** export, and track live In-App & Notification Bar progress with elapsed timing.
* **Focused Notepad & Mini Theatre**: Clean unselected vs selected controls across Notepad `Done`, Reorder, and floating actions, non-colliding slide trays, and one-tap **Mini Theatre** fullscreen toggle with dedicated lock.
* **Biometric Security, Studios, Trackball & Quick Capture**: Default Biometric locks + KitKat Calculator Disguise, 97-element Theme/Sounds/Combined Studios with Date/Time scheduler, Floating Trackball + HTML5 Plugins, Notification Tile & Home Widget.

---

## Specifications

| Property | Value |
| :--- | :--- |
| **Package ID** | `com.unique.select.notes` |
| **Current Release** | `v3.0.5` (`versionCode 61`) |
| **Android Support** | Android 4.4 KitKat (`minSdk 19`) – Android 17 (`targetSdk 37`) |
| **Storage & Security** | Local IndexedDB + App-Private & Scoped Device Storage + Keystore Credentials |
| **Download APK** | [`Unique-Select-Notes-v3.0.5.apk`](https://github.com/uniqueselect/Notes/releases/tag/v3.0.5) |
| **License** | [Proprietary Software License (All Rights Reserved)](#license) |

---

## Build From Source (`3.0.5`)

```bash
git clone -b 3.0.5 https://github.com/uniqueselect/Notes.git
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
