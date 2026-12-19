# Notes

[![Release](https://img.shields.io/github/v/release/uniqueselect/Notes?color=38BDF8&style=flat-square)](https://github.com/uniqueselect/Notes/releases)
[![Android](https://img.shields.io/badge/Android-4.4%E2%80%9317%20(API%2019%E2%80%9337)-3DDC84?style=flat-square)](https://developer.android.com)
[![Offline](https://img.shields.io/badge/Privacy-100%25%20Offline-0F52BA?style=flat-square)](#specifications)
[![License](https://img.shields.io/badge/License-Proprietary%20All%20Rights%20Reserved-red?style=flat-square)](#license)

Offline-first Android **Notes & File Manager** hybrid by **[Unique Select](https://github.com/uniqueselect)** (`com.unique.select.notes`) — one-glance workspace, Standard & Private Spaces, Sticky Foreground Notification Tile, Redesigned In-Widget Capture, Settings Targets, KitKat Calculator Disguise, `.usntheme` Theme Studio, and Android **4.4–17 (API 19–37)** support.

> [!TIP]
> **Branch & Release Model**
> * **`main`**: Overview README & License only.
> * **`2.9.3`** *(Current)*: `v2.9.3` (`versionCode 49`) source & build script · [Download APK](https://github.com/uniqueselect/Notes/releases/tag/v2.9.3)
> * **Prior Versions**: `2.9.2` · `2.9.1` · `2.9.0` · `2.8.9` · `2.8.8` · `2.8.7` · `2.8.6` · `2.8.5` · `2.8.4` · `2.8.3` · `2.8.2` · `2.8.1` · `2.8.0` · `2.7.9` · `2.7.7` · `2.7.6` · `2.6.3` · `2.6.2` (isolated branches).

---

## Core Capabilities

* **Sticky Foreground Notification Tile**: Backed by a dedicated `specialUse` Foreground Service (`NoteCaptureService`) so `Title → Content → Type → Subsection → Folder → Category → Tags`, typed `reset`, and `Done` work reliably even when the app is closed or swiped away, applying **Settings → Notification Tile Targets** automatically.
* **Redesigned In-Widget Selectors & One-Glance Workspace**: Separate Draft Summary & Active Step Panels run `Type`, `Standard`/`Private` Space, `Subsection`, `Folder`, `Category`, `Tags`, navigation & `Reset` confirmation directly inside the widget without skipping `Type` (freeform typing uses Android's minimal IME bar due to `RemoteViews` limits), alongside `+ File`, `+ Folder`, `Theme Studio`, and independent `#1, #2, #3...` counts per section & space.
* **KitKat Calculator Disguise, Theme Studio & Locks**: Staged `Icon & Disguise` (`KitKat Calculator`, auth default `None`, lockout protection, storage icon & title), `.usntheme` ZIP bundles, exact `AlarmManager` reminders, per-section locks, and zero `INTERNET` permission.

---

## Specifications

| Property | Value |
| :--- | :--- |
| **Package ID** | `com.unique.select.notes` |
| **Current Release** | `v2.9.3` (`versionCode 49`) |
| **Android Support** | Android 4.4 KitKat (`minSdk 19`) – Android 17 (`targetSdk 37`) |
| **Storage & Security** | Local IndexedDB + App-Private Encrypted Storage + Keystore Credentials |
| **Download APK** | [`Unique-Select-Notes-v2.9.3.apk`](https://github.com/uniqueselect/Notes/releases/tag/v2.9.3) |
| **License** | [Proprietary Software License (All Rights Reserved)](#license) |

---

## Build From Source (`2.9.3`)

```bash
git clone -b 2.9.3 https://github.com/uniqueselect/Notes.git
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
