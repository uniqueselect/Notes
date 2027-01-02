# Notes

[![Release](https://img.shields.io/github/v/release/uniqueselect/Notes?color=38BDF8&style=flat-square)](https://github.com/uniqueselect/Notes/releases)
[![Android](https://img.shields.io/badge/Android-4.4%E2%80%9317%20(API%2019%E2%80%9337)-3DDC84?style=flat-square)](https://developer.android.com)
[![License](https://img.shields.io/badge/License-Proprietary%20All%20Rights%20Reserved-red?style=flat-square)](#license)

Offline-first Android **Notes & Files +** workspace by **[Unique Select](https://github.com/uniqueselect)** (`com.unique.select.notes`) for Android **4.4–17 (API 19–37)**.

> [!TIP]
> **Branch & Release Model**
> * **`main`**: Overview README & License only.
> * **`3.0.35`** *(Latest)*: `v3.0.35` (`versionCode 91`) source · [Download APK](https://github.com/uniqueselect/Notes/releases/tag/v3.0.35)
> * **Prior Versions**: `3.0.34` · `3.0.33` · `3.0.32` · `3.0.31` · `3.0.30` · `3.0.29` · `3.0.28` · `3.0.27` · `3.0.26` · `3.0.25` · `3.0.24` · `3.0.21` · `3.0.20` · `3.0.19` · `3.0.18` · `3.0.16` · `3.0.15` · `3.0.14` · `3.0.13` · `3.0.12` · `3.10` · `3.0.9` · `3.0.8` · `3.0.7` · `3.0.6` · `3.0.5` · `3.0.4` · `3.0.3` · `3.0.2` · `3.0.1` · `2.9.8` · `2.9.7` · `2.9.6` · `2.9.5` · `2.9.4` · `2.9.3` · `2.9.2` · `2.9.1` · `2.9.0` · `2.8.9` · `2.8.8` · `2.8.7` · `2.8.6` · `2.8.5` · `2.8.4` · `2.8.3` · `2.8.2` · `2.8.1` · `2.8.0` · `2.7.9` · `2.7.7` · `2.7.6` · `2.6.3` · `2.6.2` (isolated branches).

---

## Core Capabilities

* **Native Mini Theatre, Date/Countdown HUD & Log Terminal**: Isolated per-Note / per-Article / Home Mini Theatre stages, `MediaCodec` (`HW`, `HW+`, `SW`), bottom-aligned Fullscreen toolbar above Arrow Slide Panel, floating PIP, `.lrc`/`.srt` sync & Stream URL; single-word transitional left/right handle HUD (`42–60s` slow-steady readability, Date display on date timers, Digital/Analog clock) + hold-handle scoped **Log Terminal** (`YYYY-MM-DD HH:MM:SS` history, bottom Reset / Lock / Back).
* **Notepad, Copy Text, Uniform Night Mode & Theme Studio**: Ascending `#1` Assign Counts, multi-select **Copy Text** (both floating above Copy/Move/Queue & inside Bulk Actions), `Save Note` default Timer, optical screen-wide **Night Mode**, 4-tab **Theme Studio** (`UI Sounds`, `Themes`, `Combined`, `Live`), vertical Workspace-style FAQ/About lists, **Full Reset** beside `Settings & Tools`, Cropper, Watermarks, Trackball & Plugins.
* **Archive Explorer, Files + & Independent Locks**: Ordered Archive & Gallery panels, encrypted ZIP/`7z` inspection, `Files +` storage manager, and vertical Multi-Factor Biometric/PIN/Password locks for App, Notes, Articles, Folders, Mini Theatre & Log Terminal.

---

## Specifications

| Property | Value |
| :--- | :--- |
| **Package ID** | `com.unique.select.notes` |
| **Current Release** | `v3.0.35` (`versionCode 91`) |
| **Android Support** | Android 4.4 KitKat (`minSdk 19`) – Android 17 (`targetSdk 37`) |
| **Storage & Security** | Local IndexedDB, Scoped Storage & Independent Multi-Factor Locks |
| **Download APK** | [`Unique-Select-Notes-v3.0.35.apk`](https://github.com/uniqueselect/Notes/releases/tag/v3.0.35) |
| **License** | [Proprietary Software License (All Rights Reserved)](#license) |

---

## Build From Source (`3.0.35`)

```bash
git clone -b 3.0.35 https://github.com/uniqueselect/Notes.git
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
