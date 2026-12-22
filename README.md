# Notes

[![Release](https://img.shields.io/github/v/release/uniqueselect/Notes?color=38BDF8&style=flat-square)](https://github.com/uniqueselect/Notes/releases)
[![Android](https://img.shields.io/badge/Android-4.4%E2%80%9317%20(API%2019%E2%80%9337)-3DDC84?style=flat-square)](https://developer.android.com)
[![Offline](https://img.shields.io/badge/Privacy-100%25%20Offline-0F52BA?style=flat-square)](#specifications)
[![License](https://img.shields.io/badge/License-Proprietary%20All%20Rights%20Reserved-red?style=flat-square)](#license)

Offline-first Android **Notes & Files +** workspace by **[Unique Select](https://github.com/uniqueselect)** (`com.unique.select.notes`) across Android **4.4–17 (API 19–37)** with zero network permissions.

> [!TIP]
> **Branch & Release Model**
> * **`main`**: Overview README & License only.
> * **`3.0.3`** *(Latest)*: `v3.0.3` (`versionCode 59`) source & build script · [Download APK](https://github.com/uniqueselect/Notes/releases/tag/v3.0.3)
> * **Prior Versions**: `3.0.2` · `3.0.1` · `2.9.8` · `2.9.7` · `2.9.6` · `2.9.5` · `2.9.4` · `2.9.3` · `2.9.2` · `2.9.1` · `2.9.0` · `2.8.9` · `2.8.8` · `2.8.7` · `2.8.6` · `2.8.5` · `2.8.4` · `2.8.3` · `2.8.2` · `2.8.1` · `2.8.0` · `2.7.9` · `2.7.7` · `2.7.6` · `2.6.3` · `2.6.2` (isolated branches).

---

## Core Capabilities

* **Files + & Device Storage**: Double-tap **Files** for **Files +** and **Private Files +** across Internal Storage, External SD & USB OTG with format/extension filters, `#` counts, Subsections, isolated Section Categories/Tags, full Notepad/Move/Copy/Export/Archive/Hide actions, and lock protection.
* **Notepad Ice-Frost Slide Panel & Blank Mini Theatre**: Minimal ice-frost arrow handle in Notepad reveals 10 uniform tool buttons (including direct Fullscreen **Mini Theatre** launch and Done); Home's 5-action dock sits inside the Bottom Slide Panel above Search across Notepad & Mini Theatre Fullscreen; Mini Theatre supports blank direct entry, Pick Folder/File/Note/Media, full-width Clear Theatre, and dedicated PIN/Password + Biometric lock.
* **Biometric-First Security & Calculator Disguise**: Standard/Private App, Notepad, and Per-Section locks defaulting to **Biometric** (with PIN/Password options and per-scope Reset), plus KitKat Calculator Disguise.
* **Trackball, Curved Radial, Studios & Quick Capture**: Long-press the slide handle for movable Floating Trackball + Cursor and curved **`+ Plugins`** (HTML5/ZIP runner) & **`+ Settings`**, alongside 97-element Theme/UI Sounds/Combined Studios, Date/Time scheduler, Notification Tile & Home Widget.

---

## Specifications

| Property | Value |
| :--- | :--- |
| **Package ID** | `com.unique.select.notes` |
| **Current Release** | `v3.0.3` (`versionCode 59`) |
| **Android Support** | Android 4.4 KitKat (`minSdk 19`) – Android 17 (`targetSdk 37`) |
| **Storage & Security** | Local IndexedDB + App-Private & Scoped Device Storage + Keystore Credentials |
| **Download APK** | [`Unique-Select-Notes-v3.0.3.apk`](https://github.com/uniqueselect/Notes/releases/tag/v3.0.3) |
| **License** | [Proprietary Software License (All Rights Reserved)](#license) |

---

## Build From Source (`3.0.3`)

```bash
git clone -b 3.0.3 https://github.com/uniqueselect/Notes.git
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
