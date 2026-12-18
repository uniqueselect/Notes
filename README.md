# Notes

[![Release](https://img.shields.io/github/v/release/uniqueselect/Notes?color=38BDF8&style=flat-square)](https://github.com/uniqueselect/Notes/releases)
[![Android](https://img.shields.io/badge/Android-4.4%E2%80%9317%20(API%2019%E2%80%9337)-3DDC84?style=flat-square)](https://developer.android.com)
[![Offline](https://img.shields.io/badge/Privacy-100%25%20Offline-0F52BA?style=flat-square)](#specifications)
[![License](https://img.shields.io/badge/License-Proprietary%20All%20Rights%20Reserved-red?style=flat-square)](#license)

Offline-first Android **Notes & File Manager** hybrid by **[Unique Select](https://github.com/uniqueselect)** (`com.unique.select.notes`) — one-glance workspace, Standard & Private Spaces, Notification Capture & Reminders, Single `+ • Note` Home Widget, KitKat Calculator Disguise, `.usntheme` Theme Studio, and Android **4.4–17 (API 19–37)** support.

> [!TIP]
> **Branch & Release Model**
> * **`main`**: Overview README & License only.
> * **`2.8.8`** *(Current)*: `v2.8.8` (`versionCode 44`) source & build script · [Download APK](https://github.com/uniqueselect/Notes/releases/tag/v2.8.8)
> * **Prior Versions**: `2.8.7` · `2.8.6` · `2.8.5` · `2.8.4` · `2.8.3` · `2.8.2` · `2.8.1` · `2.8.0` · `2.7.9` · `2.7.7` · `2.7.6` · `2.6.3` · `2.6.2` (isolated branches).

---

## Core Capabilities

* **Unified `+ • Note` Home Widget**: Single in-place launcher widget with Biometric/PIN/Password unlock, block-separated quick capture (`+ Note`, `+ Article`, `+ Folder`, `+ File`), inline Folder/Subsection/Category/Tag creation, live multi-scope search, and Set/Clear Notification Targets.
* **Notification Bar & Exact Reminders**: Inline `Title`, `+ Note`, `+ Article` quick capture, `Copy` / `Share` / `Unpin` on pinned notes, active target clearing, and exact Date/Time `AlarmManager` reminders across all sections.
* **Independent Section `#` Counts & Cross-Section Move**: Independent `#1, #2, #3...` numbering per section & space (`Notes`, `Articles`, `Folders`, `Files`, `Drafts`, `Hidden`, `Archived`, `Trash`, `Categories`, `Tags`) with automatic `#` assignment and swap-on-assign across moves.
* **KitKat Disguise, Theme Studio & Locks**: Staged `Icon & Disguise` (default auth `None`, safe secret reset, custom title & storage icon), portable `.usntheme` ZIP bundles (`v2.8.8` map), per-section locks, exact-name external file write-back, and zero `INTERNET` permission.

---

## Specifications

| Property | Value |
| :--- | :--- |
| **Package ID** | `com.unique.select.notes` |
| **Current Release** | `v2.8.8` (`versionCode 44`) |
| **Android Support** | Android 4.4 KitKat (`minSdk 19`) – Android 17 (`targetSdk 37`) |
| **Storage & Security** | Local IndexedDB + App-Private Encrypted Storage + Keystore Credentials |
| **Download APK** | [`Unique-Select-Notes-v2.8.8.apk`](https://github.com/uniqueselect/Notes/releases/tag/v2.8.8) |
| **License** | [Proprietary Software License (All Rights Reserved)](#license) |

---

## Build From Source (`2.8.8`)

```bash
git clone -b 2.8.8 https://github.com/uniqueselect/Notes.git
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
