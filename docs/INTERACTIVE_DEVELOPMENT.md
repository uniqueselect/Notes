# Interactive Android Development and Browser Preview Environment

This environment turns **Unique Select Notes** into a cloud-hosted, live-streamed Android development system.

## Overview
1. **GitHub Actions Runner**: Boots a hardware-accelerated Android 14 (`pixel_6`, API 34) virtual device with KVM acceleration.
2. **Web Streamer & Control Server (`dev-environment/server.py`)**: Streams the emulator screen live via multipart/x-mixed-replace MJPEG / dynamic Canvas and translates touch, swipe, and keyboard interactions into real ADB events.
3. **Cloudflare Tunnel (`cloudflared`)**: Creates an end-to-end encrypted public HTTPS endpoint (`https://*.trycloudflare.com`) accessible from any Android phone browser without installing an APK.
4. **Hot-Reload In-Place Rebuild**: Pushing code updates allows the running runner to execute `git pull`, `gradle assembleDebug`, and `adb install -r` inside the *same running emulator session* in under 30 seconds, preserving app data and session state.
5. **AI Agent Automation**: Exposes REST endpoints (`/api/screenshot`, `/api/ui_hierarchy`, `/api/logcat`, `/api/tap`, `/api/swipe`, `/api/key`) and the local CLI [`tools/usn-session.sh`](../tools/usn-session.sh).

---

## Quick Start

### 1. Start the Cloud Emulator Session
From the Ubuntu server repository root:
```bash
tools/usn-session.sh start
```
This triggers the [Interactive Android Dev & Live Browser Stream](https://github.com/uniqueselect/Notes/actions/workflows/interactive-android.yml) workflow on branch `2.6`.

### 2. Open on Your Phone Browser
Get the active streaming URL:
```bash
tools/usn-session.sh url
```
Open the printed HTTPS link (e.g. `https://xxxx.trycloudflare.com/?token=usn-dev-secret`) in Chrome or your preferred browser on your Android phone.

### 3. Hot-Reload Code Changes
When changes are committed and pushed to branch `2.6`:
- Tap **🚀 Rebuild & Deploy** in the browser interface, OR
- Run from Ubuntu terminal:
  ```bash
  tools/usn-session.sh rebuild
  ```
The runner pulls the latest git commit, compiles the debug APK, installs it, and relaunches the app inside the existing emulator in ~25 seconds.

### 4. AI Automated Testing & Diagnostics
- Capture current screenshot:
  ```bash
  tools/usn-session.sh screenshot /tmp/screen.png
  ```
- View live Logcat:
  ```bash
  tools/usn-session.sh logcat 150
  ```
- Send touch or key:
  ```bash
  tools/usn-session.sh tap 540 1200
  tools/usn-session.sh key 4 # Back button
  ```

### 5. Stop Session
```bash
tools/usn-session.sh stop
```
