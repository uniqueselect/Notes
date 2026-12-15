# Unique Select Notes

[![Release](https://img.shields.io/github/v/release/uniqueselect/Notes?color=3B82F6&style=flat-square)](https://github.com/uniqueselect/Notes/releases)
[![Android](https://img.shields.io/badge/Android-8.0%E2%80%9316%20(API%2026%E2%80%9336)-3DDC84?style=flat-square)](https://developer.android.com)
[![Offline](https://img.shields.io/badge/Network-100%25%20Offline-0F52BA?style=flat-square)](#specifications)
[![License](https://img.shields.io/badge/License-GPL--3.0-blue?style=flat-square)](https://github.com/uniqueselect/Notes/blob/2.6.3/LICENSE)

Offline-first Android notes and folder workspace by **Unique Select** (`com.unique.select.notes`). Built on a compact WebView shell, IndexedDB storage, and Keystore-encrypted local attachments.

> [!TIP]
> **Branch & Release Organization**
> * **`main`**: Project overview (`README.md` only).
> * **`2.6.3`**: Latest source (`v2.6.3`, `versionCode 19`) and standalone build script (`tools/build-standalone-apk.sh`).
> * **`2.6.2`**: Previous Kotlin/Room release (`v2.6.2`).
> * Upcoming releases live on their own version-named branches for clean separation.
> * **Download**: [`Unique-Select-Notes-v2.6.3-test.apk`](https://github.com/uniqueselect/Notes/releases/download/v2.6.3/Unique-Select-Notes-v2.6.3-test.apk) · [`Source ZIP`](https://github.com/uniqueselect/Notes/releases/download/v2.6.3/Unique-Select-Notes-v2.6.3-source.zip) · [`SHA256SUMS.txt`](https://github.com/uniqueselect/Notes/releases/download/v2.6.3/SHA256SUMS.txt)

> [!WARNING]
> **Notice & Fresh-Install Behavior**
> * `v2.6.3` stores notes in the `unique-select-notes-263` IndexedDB database and does not auto-migrate older `v2.6.2` Room databases; restore backups via **More → Restore backup**.
> * The standalone APK is signed with a test key (`notes-test.jks`) and will not overwrite installations signed with a different key. Verify `SHA256SUMS.txt` before installing.

## Key Capabilities

* **Zero-Scroll Dashboard**: Compact workspace stats, segmented `Notes` / `Folders` / `More` views, instant search, sort, filters (`All`, `Pinned`, `Hidden`, `Archive`, `Trash`), and button pagination.
* **Rich-Text Editor & Folders**: WYSIWYG formatting, pinning, archiving, hiding, timed expiry actions, folder cover images, and folder file collections.
* **Encrypted Local Attachments**: Picked images and files are encrypted via Android Keystore (`WebAttachmentStorage`) and served from app-private storage (`NativeFileProvider`).
* **JSON & 7z Backups**: Offline workspace export and restore with chunked attachment transfer and JSON fallback.
* **100% Offline & Strict CSP**: No `INTERNET` permission; enforces `connect-src 'none'` with zero external network calls.

## Specifications

| Property | Details |
| :--- | :--- |
| **Package ID** | `com.unique.select.notes` |
| **Compatibility** | Android 8.0 (`minSdk 26`) – Android 16 (`targetSdk 36`) |
| **Latest Version** | `2.6.3` (`versionCode 19`) |
| **Storage** | IndexedDB (`unique-select-notes-263`) + Keystore-encrypted files |
| **License** | [GNU General Public License v3.0](https://github.com/uniqueselect/Notes/blob/2.6.3/LICENSE) |
| **Latest Branch** | [`2.6.3`](https://github.com/uniqueselect/Notes/tree/2.6.3) |
| **Download** | [`Unique-Select-Notes-v2.6.3-test.apk`](https://github.com/uniqueselect/Notes/releases/tag/v2.6.3) |

## Build From Source (`2.6.3`)

```bash
git clone -b 2.6.3 https://github.com/uniqueselect/Notes.git
cd Notes
bash tools/build-standalone-apk.sh
```
