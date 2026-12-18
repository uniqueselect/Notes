# Notes

[![Release](https://img.shields.io/github/v/release/uniqueselect/Notes?color=38BDF8&style=flat-square)](https://github.com/uniqueselect/Notes/releases)
[![Android](https://img.shields.io/badge/Android-4.4%E2%80%9317%20(API%2019%E2%80%9337)-3DDC84?style=flat-square)](https://developer.android.com)
[![Offline](https://img.shields.io/badge/Privacy-100%25%20Offline-0F52BA?style=flat-square)](#specifications)
[![License](https://img.shields.io/badge/License-Proprietary%20All%20Rights%20Reserved-red?style=flat-square)](#license)

Offline-first Android **Notes & File Manager** hybrid by **[Unique Select](https://github.com/uniqueselect)** (`com.unique.select.notes`) — one-glance workspace, Standard & Private Spaces, 4-Stage Single-Tile Notification Capture, Matching In-Place Home Widget, Scheduled Reminders, KitKat Calculator Disguise, `.usntheme` Theme Studio, and Android **4.4–17 (API 19–37)** support.

> [!TIP]
> **Branch & Release Model**
> * **`main`**: Overview README & License only.
> * **`2.9.0`** *(Current)*: `v2.9.0` (`versionCode 46`) source & build script · [Download APK](https://github.com/uniqueselect/Notes/releases/tag/v2.9.0)
> * **Prior Versions**: `2.8.9` · `2.8.8` · `2.8.7` · `2.8.6` · `2.8.5` · `2.8.4` · `2.8.3` · `2.8.2` · `2.8.1` · `2.8.0` · `2.7.9` · `2.7.7` · `2.7.6` · `2.6.3` · `2.6.2` (isolated branches).

---

## Core Capabilities

* **Single-Tile Notification Capture (4 Stages)**: One tile progresses sequentially (`Title`, `Content`, `Type` → `Subsection`, `Folder`, `Category` → `Tags`, `Set Target`, `Reset` → `Done`) with a live input snippet; commits to `Notes`, `Articles`, or `Files` only on `Done` and loops back to Stage 1.
* **In-Place Resizable Home Widget**: Mirrors the exact 4-stage flow and dynamic preview scaling directly over the home screen (`Expand` workspace with full typing, pasting, dropdown organization, `Reset`, and `Done`) with zero app redirect.
* **Independent Section `#` Counts & Cross-Section Organization**: Independent `#1, #2, #3...` per section & space (`Notes`, `Articles`, `Folders`, `Files`, `Drafts`, `Hidden`, `Archived`, `Trash`, `Categories`, `Tags`) with automatic renumbering on moves.
* **KitKat Calculator Disguise, Theme Studio & Locks**: Staged `Icon & Disguise` (`KitKat Calculator`, auth default `None`, safe secret reset, custom title & icon), `.usntheme` ZIP bundles, exact `AlarmManager` reminders, per-section locks, and zero `INTERNET` permission.

---

## Specifications

| Property | Value |
| :--- | :--- |
| **Package ID** | `com.unique.select.notes` |
| **Current Release** | `v2.9.0` (`versionCode 46`) |
| **Android Support** | Android 4.4 KitKat (`minSdk 19`) – Android 17 (`targetSdk 37`) |
| **Storage & Security** | Local IndexedDB + App-Private Encrypted Storage + Keystore Credentials |
| **Download APK** | [`Unique-Select-Notes-v2.9.0.apk`](https://github.com/uniqueselect/Notes/releases/tag/v2.9.0) |
| **License** | [Proprietary Software License (All Rights Reserved)](#license) |

---

## Build From Source (`2.9.0`)

```bash
git clone -b 2.9.0 https://github.com/uniqueselect/Notes.git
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
