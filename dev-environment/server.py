#!/usr/bin/env python3
"""
Interactive Android Emulator Web Streamer, Mouse Touchpad, and AI Control Gateway.
Serves a mobile-friendly browser interface featuring live streaming, precision mouse touchpad,
direct touch, hardware controls, and REST APIs for automated inspection, logcat, and live rebuilds.
"""

import os
import sys
import time
import json
import socket
import logging
import argparse
import subprocess
import threading
from urllib.parse import urlparse, parse_qs
from http.server import HTTPServer, BaseHTTPRequestHandler
from socketserver import ThreadingMixIn

logging.basicConfig(level=logging.INFO, format="%(asctime)s [%(levelname)s] %(message)s")

PACKAGE_NAME = "com.unique.select.notes"
MAIN_ACTIVITY = "com.unique.select.notes/.MainActivity"
AUTH_TOKEN = os.environ.get("USN_SESSION_TOKEN", "usn-dev-secret")
SCREEN_WIDTH = 1080
SCREEN_HEIGHT = 2400

# Global state
latest_frame = b""
frame_lock = threading.Lock()
frame_cond = threading.Condition(frame_lock)
is_running = True
build_in_progress = False
build_log = ""


def run_adb(cmd, timeout=15):
    """Executes an adb command safely and returns stdout."""
    try:
        proc = subprocess.run(["adb"] + cmd, stdout=subprocess.PIPE, stderr=subprocess.PIPE, timeout=timeout)
        return proc.stdout.decode("utf-8", errors="replace").strip()
    except Exception as e:
        logging.error(f"ADB error running {cmd}: {e}")
        return ""


def get_screen_size():
    """Detects the emulator screen resolution."""
    global SCREEN_WIDTH, SCREEN_HEIGHT
    output = run_adb(["shell", "wm", "size"])
    for line in output.splitlines():
        if "size:" in line:
            parts = line.split(":")[-1].strip().split("x")
            if len(parts) == 2:
                try:
                    SCREEN_WIDTH, SCREEN_HEIGHT = int(parts[0]), int(parts[1])
                    logging.info(f"Detected screen resolution: {SCREEN_WIDTH}x{SCREEN_HEIGHT}")
                    return
                except ValueError:
                    pass


def capture_frame():
    """Captures a single screenshot as JPEG/PNG bytes using screencap."""
    try:
        proc = subprocess.run(["adb", "exec-out", "screencap", "-p"], stdout=subprocess.PIPE, stderr=subprocess.DEVNULL, timeout=5)
        if proc.returncode == 0 and len(proc.stdout) > 1000:
            return proc.stdout
    except Exception as e:
        logging.error(f"Screencap failed: {e}")
    return None


def screen_capture_worker():
    """Continuous background worker capturing display frames at ~12-15 fps."""
    global latest_frame, is_running
    logging.info("Starting screen capture worker thread...")
    while is_running:
        frame = capture_frame()
        if frame:
            with frame_lock:
                latest_frame = frame
                frame_cond.notify_all()
        time.sleep(0.07)


class ThreadedHTTPServer(ThreadingMixIn, HTTPServer):
    daemon_threads = True


class EmulatorRequestHandler(BaseHTTPRequestHandler):
    def log_message(self, format, *args):
        pass

    def check_auth(self):
        query = parse_qs(urlparse(self.path).query)
        token = query.get("token", [None])[0]
        header_token = self.headers.get("X-Session-Token")
        if token == AUTH_TOKEN or header_token == AUTH_TOKEN:
            return True
        auth_header = self.headers.get("Authorization", "")
        if auth_header.startswith("Bearer ") and auth_header[7:].strip() == AUTH_TOKEN:
            return True
        return False

    def send_auth_failed(self):
        self.send_response(401)
        self.send_header("Content-Type", "application/json")
        self.send_header("WWW-Authenticate", 'Bearer realm="USN Remote Emulator"')
        self.end_headers()
        self.wfile.write(json.dumps({"error": "Unauthorized. Provide valid ?token= or Authorization header."}).encode("utf-8"))

    def send_json(self, data, code=200):
        self.send_response(code)
        self.send_header("Content-Type", "application/json")
        self.send_header("Access-Control-Allow-Origin", "*")
        self.end_headers()
        self.wfile.write(json.dumps(data, indent=2).encode("utf-8"))

    def do_OPTIONS(self):
        self.send_response(200)
        self.send_header("Access-Control-Allow-Origin", "*")
        self.send_header("Access-Control-Allow-Methods", "GET, POST, OPTIONS")
        self.send_header("Access-Control-Allow-Headers", "Content-Type, Authorization, X-Session-Token")
        self.end_headers()

    def do_GET(self):
        parsed = urlparse(self.path)
        path = parsed.path

        if not self.check_auth():
            self.send_auth_failed()
            return

        if path in ("/", "/index.html"):
            self.handle_index()
        elif path == "/stream":
            self.handle_stream()
        elif path == "/api/screenshot":
            self.handle_screenshot()
        elif path == "/api/status":
            self.handle_status()
        elif path == "/api/logcat":
            self.handle_logcat(parsed)
        elif path == "/api/ui_hierarchy":
            self.handle_ui_hierarchy()
        else:
            self.send_response(404)
            self.end_headers()

    def do_POST(self):
        parsed = urlparse(self.path)
        path = parsed.path

        if not self.check_auth():
            self.send_auth_failed()
            return

        content_length = int(self.headers.get("Content-Length", 0))
        post_data = self.rfile.read(content_length) if content_length > 0 else b""
        payload = {}
        if post_data:
            try:
                payload = json.loads(post_data.decode("utf-8"))
            except Exception:
                pass

        if path == "/api/tap":
            x = int(payload.get("x", 0))
            y = int(payload.get("y", 0))
            res = run_adb(["shell", "input", "tap", str(x), str(y)])
            self.send_json({"status": "ok", "action": "tap", "x": x, "y": y, "result": res})
        elif path == "/api/swipe":
            x1 = int(payload.get("x1", 0))
            y1 = int(payload.get("y1", 0))
            x2 = int(payload.get("x2", 0))
            y2 = int(payload.get("y2", 0))
            duration = int(payload.get("duration", 300))
            res = run_adb(["shell", "input", "swipe", str(x1), str(y1), str(x2), str(y2), str(duration)])
            self.send_json({"status": "ok", "action": "swipe", "from": [x1, y1], "to": [x2, y2], "result": res})
        elif path == "/api/key":
            keycode = str(payload.get("key", payload.get("keycode", "3")))
            res = run_adb(["shell", "input", "keyevent", keycode])
            self.send_json({"status": "ok", "action": "key", "keycode": keycode, "result": res})
        elif path == "/api/text":
            text = str(payload.get("text", ""))
            escaped = text.replace(" ", "%s").replace("&", "\\&").replace("'", "\\'")
            res = run_adb(["shell", "input", "text", escaped])
            self.send_json({"status": "ok", "action": "text", "text": text, "result": res})
        elif path == "/api/restart_app":
            run_adb(["shell", "am", "force-stop", PACKAGE_NAME])
            time.sleep(0.5)
            res = run_adb(["shell", "monkey", "-p", PACKAGE_NAME, "-c", "android.intent.category.LAUNCHER", "1"])
            self.send_json({"status": "ok", "action": "restart_app", "result": res})
        elif path == "/api/clear_data":
            run_adb(["shell", "pm", "clear", PACKAGE_NAME])
            time.sleep(0.5)
            res = run_adb(["shell", "monkey", "-p", PACKAGE_NAME, "-c", "android.intent.category.LAUNCHER", "1"])
            self.send_json({"status": "ok", "action": "clear_data", "result": res})
        elif path == "/api/rebuild":
            self.handle_rebuild(parse_qs(parsed.query), payload)
        elif path == "/api/deploy":
            self.handle_deploy(post_data)
        elif path == "/api/stop":
            global is_running
            is_running = False
            self.send_json({"status": "terminating", "message": "Interactive session shutting down."})
            threading.Thread(target=lambda: (time.sleep(1), os._exit(0))).start()
        else:
            self.send_response(404)
            self.end_headers()

    def handle_stream(self):
        """Sends continuous multipart/x-mixed-replace MJPEG stream."""
        self.send_response(200)
        self.send_header("Content-Type", "multipart/x-mixed-replace; boundary=frame")
        self.send_header("Cache-Control", "no-cache, no-store, must-revalidate")
        self.send_header("Pragma", "no-cache")
        self.send_header("Access-Control-Allow-Origin", "*")
        self.end_headers()

        last_sent = b""
        try:
            while is_running:
                with frame_lock:
                    if latest_frame == last_sent or not latest_frame:
                        frame_cond.wait(timeout=0.2)
                    frame_bytes = latest_frame

                if frame_bytes and frame_bytes != last_sent:
                    last_sent = frame_bytes
                    self.wfile.write(b"--frame\r\n")
                    self.wfile.write(b"Content-Type: image/png\r\n")
                    self.wfile.write(f"Content-Length: {len(frame_bytes)}\r\n\r\n".encode("utf-8"))
                    self.wfile.write(frame_bytes)
                    self.wfile.write(b"\r\n")
                    self.wfile.flush()
        except (BrokenPipeError, ConnectionResetError):
            pass

    def handle_screenshot(self):
        with frame_lock:
            frame_bytes = latest_frame
        if not frame_bytes:
            frame_bytes = capture_frame()
        if frame_bytes:
            self.send_response(200)
            self.send_header("Content-Type", "image/png")
            self.send_header("Content-Length", str(len(frame_bytes)))
            self.send_header("Access-Control-Allow-Origin", "*")
            self.end_headers()
            self.wfile.write(frame_bytes)
        else:
            self.send_response(503)
            self.end_headers()

    def handle_status(self):
        top_activity = run_adb(["shell", "dumpsys", "activity", "activities"], timeout=8)
        top_line = ""
        for line in top_activity.splitlines():
            if "topResumedActivity=" in line or "mResumedActivity" in line:
                top_line = line.strip()
                break

        uptime = run_adb(["shell", "uptime"])
        get_screen_size()

        self.send_json({
            "status": "online",
            "package": PACKAGE_NAME,
            "version": "2.6.1",
            "topActivity": top_line,
            "screen": {
                "width": SCREEN_WIDTH,
                "height": SCREEN_HEIGHT
            },
            "uptime": uptime,
            "buildInProgress": build_in_progress
        })

    def handle_logcat(self, parsed):
        query = parse_qs(parsed.query)
        lines = int(query.get("lines", [100])[0])
        tag = query.get("tag", [None])[0]
        cmd = ["logcat", "-d", "-t", str(lines)]
        if tag:
            cmd.extend(["-s", tag])
        logs = run_adb(cmd, timeout=10)
        self.send_json({"status": "ok", "lines": lines, "logs": logs})

    def handle_ui_hierarchy(self):
        run_adb(["shell", "uiautomator", "dump", "/sdcard/window_dump.xml"], timeout=10)
        xml = run_adb(["shell", "cat", "/sdcard/window_dump.xml"], timeout=10)
        self.send_json({"status": "ok", "hierarchy": xml})

    def handle_rebuild(self, query=None, payload=None):
        global build_in_progress, build_log
        if build_in_progress:
            self.send_json({"status": "busy", "message": "Build already in progress."})
            return

        target_branch = "2.6.2"
        if query and "branch" in query:
            target_branch = query["branch"][0]
        elif payload and isinstance(payload, dict) and "branch" in payload:
            target_branch = str(payload["branch"])

        def rebuild_job():
            global build_in_progress, build_log
            build_in_progress = True
            logging.info(f"Starting fast in-place rebuild with Gradle daemon on branch {target_branch}...")
            try:
                subprocess.run(["git", "fetch", "origin"], capture_output=True, timeout=60)
                subprocess.run(["git", "checkout", target_branch], capture_output=True, timeout=30)
                p1 = subprocess.run(["git", "pull", "origin", target_branch], capture_output=True, text=True, timeout=60)
                build_log = f"=== Git Pull ({target_branch}) ===\n{p1.stdout}\n{p1.stderr}\n"
                # Using daemon and build-cache for fast incremental builds
                p2 = subprocess.run(["gradle", "--daemon", "--build-cache", ":app:assembleDebug"], capture_output=True, text=True, timeout=300)
                build_log += f"=== Gradle AssembleDebug ===\n{p2.stdout}\n{p2.stderr}\n"
                if p2.returncode == 0:
                    apk_path = "app/build/outputs/apk/debug/app-debug.apk"
                    if os.path.exists(apk_path):
                        inst = subprocess.run(["adb", "install", "-r", "--fastdeploy", apk_path], capture_output=True, text=True, timeout=60)
                        if inst.returncode != 0:
                            inst = subprocess.run(["adb", "install", "-r", apk_path], capture_output=True, text=True, timeout=60)
                        build_log += f"=== ADB Install ===\n{inst.stdout}\n{inst.stderr}\n"
                        subprocess.run(["adb", "shell", "monkey", "-p", PACKAGE_NAME, "-c", "android.intent.category.LAUNCHER", "1"], timeout=10)
                        build_log += "=== App Relaunched Successfully ==="
            except Exception as e:
                build_log += f"\nERROR: {e}\n"
            finally:
                build_in_progress = False

        threading.Thread(target=rebuild_job).start()
        self.send_json({"status": "started", "branch": target_branch, "message": f"Incremental rebuild and redeploy started on branch {target_branch}."})

    def handle_deploy(self, apk_bytes):
        temp_apk = "/tmp/uploaded_app.apk"
        with open(temp_apk, "wb") as f:
            f.write(apk_bytes)
        inst = run_adb(["install", "-r", temp_apk])
        run_adb(["shell", "monkey", "-p", PACKAGE_NAME, "-c", "android.intent.category.LAUNCHER", "1"])
        self.send_json({"status": "ok", "action": "deploy", "result": inst})

    def handle_index(self):
        """Serves the responsive web app with integrated precision mouse touchpad."""
        html = f"""<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1, maximum-scale=1, user-scalable=no, viewport-fit=cover">
<title>Unique Select Notes — Cloud Emulator & Touchpad</title>
<style>
  * {{ box-sizing: border-box; margin: 0; padding: 0; -webkit-tap-highlight-color: transparent; }}
  body {{
    background: #0d1117;
    color: #e6edf3;
    font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, Helvetica, Arial, sans-serif;
    display: flex;
    flex-direction: column;
    height: 100vh;
    height: 100dvh;
    overflow: hidden;
  }}
  header {{
    background: #161b22;
    padding: 7px 12px;
    display: flex;
    align-items: center;
    justify-content: space-between;
    border-bottom: 1px solid #30363d;
    font-size: 13px;
    font-weight: 600;
    flex-shrink: 0;
  }}
  .badge {{
    background: #238636;
    color: #fff;
    padding: 2px 8px;
    border-radius: 12px;
    font-size: 11px;
    letter-spacing: 0.5px;
    display: inline-flex;
    align-items: center;
    gap: 4px;
  }}
  .pulse {{
    width: 6px;
    height: 6px;
    background: #7ee787;
    border-radius: 50%;
    animation: blink 1.2s infinite ease-in-out;
  }}
  @keyframes blink {{ 0%, 100% {{ opacity: 1; }} 50% {{ opacity: 0.3; }} }}

  /* Screen Display Viewport */
  #app-body {
    display: flex;
    flex-direction: column;
    flex: 1;
    height: calc(100vh - 38px);
    overflow: hidden;
  }
  #screen-container {
    flex: 1;
    display: flex;
    justify-content: center;
    align-items: center;
    background: #010409;
    position: relative;
    overflow: hidden;
    min-height: 120px;
    padding: 2px;
  }
  #screen-wrapper {
    position: relative;
    display: flex;
    justify-content: center;
    align-items: center;
    height: 100%;
    max-height: 100%;
    max-width: 100%;
  }
  #android-screen {
    display: block;
    max-width: 100%;
    max-height: 100%;
    width: auto;
    height: 100%;
    object-fit: contain;
    user-select: none;
    border-radius: 4px;
    box-shadow: 0 4px 20px rgba(0,0,0,0.8);
  }
  @media (min-width: 768px) {{
    #app-body {{
      flex-direction: row;
    }}
    #screen-container {{
      flex: 1;
      height: 100%;
    }}
    #deck {{
      width: 390px;
      height: 100%;
      border-top: none;
      border-left: 1px solid #30363d;
      overflow-y: auto;
    }}
  }}
  #touch-overlay {{
    position: absolute;
    top: 0;
    left: 0;
    width: 100%;
    height: 100%;
    cursor: default;
    z-index: 10;
  }}

  /* High-Precision Virtual Cursor */
  #virtual-cursor {{
    position: absolute;
    top: 50%;
    left: 50%;
    width: 24px;
    height: 24px;
    margin-left: -2px;
    margin-top: -2px;
    pointer-events: none;
    z-index: 50;
    transition: transform 0.05s ease-out;
  }}
  #cursor-svg {{
    filter: drop-shadow(0 2px 4px rgba(0,0,0,0.9));
  }}
  .cursor-ripple {{
    position: absolute;
    top: 2px;
    left: 2px;
    width: 16px;
    height: 16px;
    border-radius: 50%;
    border: 2px solid #00e5ff;
    animation: ripple 0.35s ease-out forwards;
    pointer-events: none;
  }}
  @keyframes ripple {{
    0% {{ transform: scale(0.5); opacity: 1; }}
    100% {{ transform: scale(2.6); opacity: 0; }}
  }}

  /* Control & Touchpad Deck */
  #deck {{
    background: #161b22;
    border-top: 1px solid #30363d;
    display: flex;
    flex-direction: column;
    flex-shrink: 0;
    padding-bottom: env(safe-area-inset-bottom, 6px);
  }}

  /* Mode Bar & Subheader */
  .deck-header {{
    display: flex;
    align-items: center;
    justify-content: space-between;
    padding: 6px 12px;
    background: #0d1117;
    border-bottom: 1px solid #21262d;
    font-size: 12px;
  }}
  .mode-switch {{
    display: flex;
    gap: 4px;
    background: #21262d;
    padding: 2px;
    border-radius: 6px;
  }}
  .mode-btn {{
    background: transparent;
    border: none;
    color: #8b949e;
    font-size: 11px;
    font-weight: 600;
    padding: 4px 8px;
    border-radius: 4px;
    cursor: pointer;
  }}
  .mode-btn.active {{
    background: #1f6feb;
    color: #fff;
  }}
  .deck-info {{
    color: #8b949e;
    font-size: 11px;
    font-family: monospace;
  }}

  /* Touchpad Surface Area */
  #touchpad-area {{
    display: flex;
    gap: 8px;
    padding: 8px 10px;
    height: 135px;
    background: #0d1117;
  }}
  #touchpad-surface {{
    flex: 1;
    background: radial-gradient(circle at center, #1c2129 0%, #161b22 100%);
    border: 1px solid #30363d;
    border-radius: 10px;
    position: relative;
    touch-action: none;
    user-select: none;
    display: flex;
    align-items: center;
    justify-content: center;
    color: #484f58;
    font-size: 12px;
    font-weight: 500;
    box-shadow: inset 0 2px 6px rgba(0,0,0,0.4);
  }}
  #touchpad-surface:active {{
    border-color: #58a6ff;
  }}
  .touchpad-grid {{
    position: absolute;
    inset: 12px;
    border: 1px dashed rgba(255,255,255,0.06);
    border-radius: 6px;
    pointer-events: none;
  }}
  #touchpad-scroll-zone {{
    width: 38px;
    background: #161b22;
    border: 1px solid #30363d;
    border-radius: 10px;
    display: flex;
    flex-direction: column;
    align-items: center;
    justify-content: center;
    gap: 6px;
    touch-action: none;
    color: #8b949e;
    font-size: 10px;
    user-select: none;
  }}
  #touchpad-scroll-zone:active {{
    background: #1f242c;
    border-color: #58a6ff;
    color: #58a6ff;
  }}

  /* Touchpad Button Row */
  .deck-actions {{
    display: flex;
    gap: 6px;
    padding: 6px 10px;
    align-items: center;
  }}
  .btn {{
    background: #21262d;
    border: 1px solid #30363d;
    color: #c9d1d9;
    padding: 8px 10px;
    border-radius: 6px;
    font-size: 12px;
    font-weight: 500;
    cursor: pointer;
    display: flex;
    align-items: center;
    justify-content: center;
    gap: 4px;
    flex: 1;
    transition: all 0.1s ease;
    user-select: none;
  }}
  .btn:active {{
    background: #30363d;
    transform: scale(0.97);
  }}
  .btn-primary {{
    background: #1f6feb;
    border-color: #388bfd;
    color: white;
    font-weight: 600;
  }}
  .btn-primary:active {{ background: #1158c7; }}
  .btn-drag-active {{
    background: #d29922 !important;
    border-color: #e3b341 !important;
    color: #0d1117 !important;
    font-weight: 700;
  }}

  /* Navigation Bar */
  .nav-bar {{
    display: flex;
    justify-content: space-around;
    padding: 6px 16px;
    background: #0d1117;
    border-top: 1px solid #21262d;
  }}
  .nav-btn {{
    background: transparent;
    border: none;
    color: #8b949e;
    font-size: 18px;
    cursor: pointer;
    padding: 3px 18px;
    border-radius: 6px;
  }}
  .nav-btn:active {{ color: #ffffff; background: #21262d; }}

  /* Input & Dev Action Bar */
  #input-bar {{
    display: flex;
    padding: 5px 10px;
    gap: 6px;
    background: #161b22;
    border-top: 1px solid #21262d;
  }}
  #type-input {{
    flex: 1;
    background: #0d1117;
    border: 1px solid #30363d;
    color: #fff;
    padding: 6px 10px;
    border-radius: 6px;
    font-size: 13px;
    outline: none;
  }}
  #type-input:focus {{ border-color: #58a6ff; }}

  #toast {{
    position: fixed;
    top: 48px;
    left: 50%;
    transform: translateX(-50%);
    background: rgba(13, 17, 23, 0.94);
    color: #7ee787;
    padding: 6px 16px;
    border-radius: 20px;
    font-size: 12px;
    border: 1px solid #238636;
    pointer-events: none;
    opacity: 0;
    transition: opacity 0.25s ease;
    z-index: 100;
  }}
</style>
</head>
<body>
  <header>
    <div>Unique Select Notes <span style="font-weight:400;color:#8b949e;">Cloud Dev</span></div>
    <div style="display:flex;gap:8px;align-items:center;">
      <button id="toggle-deck-btn" onclick="toggleDeck()" style="background:#21262d;border:1px solid #30363d;color:#c9d1d9;font-size:11px;padding:3px 8px;border-radius:4px;cursor:pointer;">📱 Max View</button>
      <div class="badge"><div class="pulse"></div> LIVE</div>
    </div>
  </header>

  <div id="app-body">
  <div id="screen-container">
    <div id="screen-wrapper">
      <img id="android-screen" src="/stream?token={AUTH_TOKEN}" alt="Android Screen Stream">
      <div id="touch-overlay"></div>
      <div id="virtual-cursor">
        <svg id="cursor-svg" width="22" height="22" viewBox="0 0 24 24" fill="none">
          <path d="M3 3l7 18 3-7 7-3L3 3z" fill="#00e5ff" stroke="#000" stroke-width="1.8"/>
        </svg>
      </div>
    </div>
  </div>

  <div id="deck">
    <div class="deck-header">
      <div class="mode-switch">
        <button id="btn-mode-touchpad" class="mode-btn active" onclick="setMode('touchpad')">🖱️ Touchpad</button>
        <button id="btn-mode-direct" class="mode-btn" onclick="setMode('direct')">📱 Direct Touch</button>
      </div>
      <div class="deck-info">
        <span id="coord-display">540, 1200</span>
        <select id="speed-select" onchange="sensitivity = parseFloat(this.value)" style="background:#21262d;color:#c9d1d9;border:1px solid #30363d;border-radius:4px;font-size:11px;padding:1px 4px;margin-left:6px;">
          <option value="0.75">0.75x</option>
          <option value="1.2" selected>1.2x</option>
          <option value="1.8">1.8x</option>
          <option value="2.5">2.5x</option>
        </select>
      </div>
    </div>

    <!-- Precision Touchpad Surface -->
    <div id="touchpad-area">
      <div id="touchpad-surface">
        <div class="touchpad-grid"></div>
        <span id="touchpad-label">Slide to move pointer · Tap to click · Wheel to scroll</span>
      </div>
      <div id="touchpad-scroll-zone" style="display:flex;flex-direction:column;gap:4px;justify-content:space-between;padding:3px;width:52px;background:#161b22;border:1px solid #30363d;border-radius:10px;">
        <button class="btn" onclick="quickScroll('up')" style="width:100%;flex:1;background:#21262d;border:1px solid #30363d;color:#58a6ff;font-size:16px;border-radius:6px;cursor:pointer;padding:0;" title="Scroll Up">▲</button>
        <span style="font-size:9px;color:#8b949e;text-align:center;user-select:none;font-weight:600;">SCROLL</span>
        <button class="btn" onclick="quickScroll('down')" style="width:100%;flex:1;background:#21262d;border:1px solid #30363d;color:#58a6ff;font-size:16px;border-radius:6px;cursor:pointer;padding:0;" title="Scroll Down">▼</button>
      </div>
    </div>

    <!-- Touchpad Action Buttons -->
    <div class="deck-actions">
      <button class="btn btn-primary" onclick="clickAtCursor()">👆 Tap (Click)</button>
      <button class="btn" id="btn-drag" onclick="toggleDrag()">✋ Drag: <span id="drag-txt">OFF</span></button>
      <button class="btn" onclick="sendKey(4)">◀ Back</button>
      <button class="btn" onclick="quickScroll('up')" style="color:#58a6ff;">▲ Up</button>
      <button class="btn" onclick="quickScroll('down')" style="color:#58a6ff;">▼ Down</button>
    </div>

    <!-- Quick Text Input -->
    <div id="input-bar">
      <input type="text" id="type-input" placeholder="Type into Android app…">
      <button class="btn btn-primary" style="flex:0 0 auto;" onclick="sendTypedText()">Send</button>
      <button class="btn" style="flex:0 0 auto;" onclick="sendKey(67)">⌫</button>
      <button class="btn" style="flex:0 0 auto;" onclick="sendKey(66)">⏎</button>
    </div>

    <!-- Dev Rebuild & Navigation -->
    <div class="deck-actions" style="padding-top:2px;">
      <button class="btn btn-primary" onclick="triggerRebuild()">🚀 Rebuild & Deploy</button>
      <button class="btn" onclick="restartApp()">🔄 Restart</button>
      <button class="btn" onclick="takeSnapshot()">📸 Screenshot</button>
    </div>

    <div class="nav-bar">
      <button class="nav-btn" onclick="sendKey(4)" title="Back">◁</button>
      <button class="nav-btn" onclick="sendKey(3)" title="Home">○</button>
      <button class="nav-btn" onclick="sendKey(187)" title="Recents">▢</button>
    </div>
  </div>
  </div>

  <div id="toast"></div>

<script>
  const token = "{AUTH_TOKEN}";
  const img = document.getElementById('android-screen');
  const overlay = document.getElementById('touch-overlay');
  const cursor = document.getElementById('virtual-cursor');
  const toast = document.getElementById('toast');
  const coordDisplay = document.getElementById('coord-display');

  let DEV_WIDTH = {SCREEN_WIDTH};
  let DEV_HEIGHT = {SCREEN_HEIGHT};

  let cursorX = Math.round(DEV_WIDTH / 2);
  let cursorY = Math.round(DEV_HEIGHT / 2);
  let sensitivity = 1.2;
  let currentMode = 'touchpad'; // 'touchpad' or 'direct'
  let isDragging = false;
  let dragStartX = 0, dragStartY = 0;

  function showToast(msg) {{
    toast.textContent = msg;
    toast.style.opacity = '1';
    setTimeout(() => {{ toast.style.opacity = '0'; }}, 2200);
  }}

  // Query actual device resolution dynamically
  fetch('/api/status?token=' + token)
    .then(r => r.json())
    .then(data => {{
      if (data.screen && data.screen.width && data.screen.height) {{
        DEV_WIDTH = data.screen.width;
        DEV_HEIGHT = data.screen.height;
        updateCursorVisual();
      }}
    }}).catch(() => {{}});

  function updateCursorVisual() {{
    const rect = img.getBoundingClientRect();
    if (rect.width === 0 || rect.height === 0) return;
    const px = (cursorX / DEV_WIDTH) * rect.width;
    const py = (cursorY / DEV_HEIGHT) * rect.height;
    cursor.style.left = px + 'px';
    cursor.style.top = py + 'px';
    coordDisplay.textContent = Math.round(cursorX) + ', ' + Math.round(cursorY);
  }}
  img.onload = updateCursorVisual;
  window.onresize = updateCursorVisual;

  function flashCursorRipple() {{
    const r = document.createElement('div');
    r.className = 'cursor-ripple';
    cursor.appendChild(r);
    setTimeout(() => r.remove(), 400);
  }}

  function setMode(mode) {{
    currentMode = mode;
    document.getElementById('btn-mode-touchpad').classList.toggle('active', mode === 'touchpad');
    document.getElementById('btn-mode-direct').classList.toggle('active', mode === 'direct');
    const tpArea = document.getElementById('touchpad-area');
    if (mode === 'direct') {{
      tpArea.style.display = 'none';
      cursor.style.display = 'none';
      overlay.style.pointerEvents = 'auto';
      showToast('Direct Touch enabled: tap screen directly');
    }} else {{
      tpArea.style.display = 'flex';
      cursor.style.display = 'block';
      overlay.style.pointerEvents = 'none';
      showToast('Touchpad enabled: glide finger on trackpad');
    }}
  }}

  function clickAtCursor() {{
    flashCursorRipple();
    postApi('/api/tap', {{ x: Math.round(cursorX), y: Math.round(cursorY) }});
  }}

  function toggleDrag() {{
    const btn = document.getElementById('btn-drag');
    const txt = document.getElementById('drag-txt');
    if (!isDragging) {{
      isDragging = true;
      dragStartX = cursorX;
      dragStartY = cursorY;
      btn.classList.add('btn-drag-active');
      txt.textContent = 'ON';
      showToast('Drag started: move cursor to destination and tap Drag again');
    }} else {{
      isDragging = false;
      btn.classList.remove('btn-drag-active');
      txt.textContent = 'OFF';
      postApi('/api/swipe', {{
        x1: Math.round(dragStartX),
        y1: Math.round(dragStartY),
        x2: Math.round(cursorX),
        y2: Math.round(cursorY),
        duration: 350
      }});
      showToast('Drag complete');
    }}
  }}

  function quickScroll(direction) {{
    const midX = Math.round(DEV_WIDTH / 2);
    if (direction === 'down') {{
      postApi('/api/swipe', {{
        x1: midX,
        y1: Math.round(DEV_HEIGHT * 0.72),
        x2: midX,
        y2: Math.round(DEV_HEIGHT * 0.28),
        duration: 250
      }});
    }} else {{
      postApi('/api/swipe', {{
        x1: midX,
        y1: Math.round(DEV_HEIGHT * 0.28),
        x2: midX,
        y2: Math.round(DEV_HEIGHT * 0.72),
        duration: 250
      }});
    }}
  }}

  // --- Touchpad Surface Event Handlers ---
  const tpSurface = document.getElementById('touchpad-surface');
  let tpLastX = 0, tpLastY = 0;
  let tpStartX = 0, tpStartY = 0, tpStartTime = 0;
  let tpMoved = false;

  tpSurface.addEventListener('touchstart', (e) => {{
    e.preventDefault();
    const t = e.touches[0];
    tpStartX = t.clientX;
    tpStartY = t.clientY;
    tpLastX = t.clientX;
    tpLastY = t.clientY;
    tpStartTime = Date.now();
    tpMoved = false;
  }}, {{ passive: false }});

  tpSurface.addEventListener('touchmove', (e) => {{
    e.preventDefault();
    const t = e.touches[0];
    const dx = t.clientX - tpLastX;
    const dy = t.clientY - tpLastY;
    tpLastX = t.clientX;
    tpLastY = t.clientY;

    if (Math.hypot(t.clientX - tpStartX, t.clientY - tpStartY) > 5) {{
      tpMoved = true;
    }}

    // Scale movement relative to device resolution and sensitivity
    const factor = sensitivity * (DEV_WIDTH / 340);
    cursorX = Math.max(0, Math.min(DEV_WIDTH, cursorX + dx * factor));
    cursorY = Math.max(0, Math.min(DEV_HEIGHT, cursorY + dy * factor));
    updateCursorVisual();
  }}, {{ passive: false }});

  tpSurface.addEventListener('touchend', (e) => {{
    e.preventDefault();
    const dt = Date.now() - tpStartTime;
    if (!tpMoved && dt < 280) {{
      if (isDragging) {{
        toggleDrag();
      }} else {{
        clickAtCursor();
      }}
    }}
  }}, {{ passive: false }});

  // Desktop Mouse Support for Touchpad
  let mouseTrackpadDown = false;
  tpSurface.addEventListener('mousedown', (e) => {{
    mouseTrackpadDown = true;
    tpStartX = e.clientX;
    tpStartY = e.clientY;
    tpLastX = e.clientX;
    tpLastY = e.clientY;
    tpStartTime = Date.now();
    tpMoved = false;
  }});
  window.addEventListener('mousemove', (e) => {{
    if (!mouseTrackpadDown) return;
    const dx = e.clientX - tpLastX;
    const dy = e.clientY - tpLastY;
    tpLastX = e.clientX;
    tpLastY = e.clientY;
    if (Math.hypot(e.clientX - tpStartX, e.clientY - tpStartY) > 5) tpMoved = true;
    const factor = sensitivity * (DEV_WIDTH / 340);
    cursorX = Math.max(0, Math.min(DEV_WIDTH, cursorX + dx * factor));
    cursorY = Math.max(0, Math.min(DEV_HEIGHT, cursorY + dy * factor));
    updateCursorVisual();
  }});
  window.addEventListener('mouseup', (e) => {{
    if (!mouseTrackpadDown) return;
    mouseTrackpadDown = false;
    const dt = Date.now() - tpStartTime;
    if (!tpMoved && dt < 280) {{
      if (isDragging) toggleDrag();
      else clickAtCursor();
    }}
  }});

  // --- Scroll Zone Handlers ---
  const scrollZone = document.getElementById('touchpad-scroll-zone');
  let szStartY = 0, szLastY = 0;
  scrollZone.addEventListener('touchstart', (e) => {{
    e.preventDefault();
    szStartY = e.touches[0].clientY;
    szLastY = szStartY;
  }}, {{ passive: false }});
  scrollZone.addEventListener('touchmove', (e) => {{
    e.preventDefault();
    const cy = e.touches[0].clientY;
    const dy = cy - szLastY;
    if (Math.abs(dy) > 28) {{
      szLastY = cy;
      quickScroll(dy < 0 ? 'down' : 'up');
    }}
  }}, {{ passive: false }});

  // --- Direct Touch Mode Fallback Handlers ---
  let dtStartX = 0, dtStartY = 0, dtStartTime = 0;
  function toDevCoords(clientX, clientY) {{
    const rect = img.getBoundingClientRect();
    const relX = (clientX - rect.left) / rect.width;
    const relY = (clientY - rect.top) / rect.height;
    return {{
      x: Math.round(Math.max(0, Math.min(1, relX)) * DEV_WIDTH),
      y: Math.round(Math.max(0, Math.min(1, relY)) * DEV_HEIGHT)
    }};
  }}

  overlay.addEventListener('touchstart', (e) => {{
    if (currentMode !== 'direct') return;
    e.preventDefault();
    const t = e.touches[0];
    const coords = toDevCoords(t.clientX, t.clientY);
    dtStartX = coords.x;
    dtStartY = coords.y;
    dtStartTime = Date.now();
  }}, {{ passive: false }});

  overlay.addEventListener('touchend', (e) => {{
    if (currentMode !== 'direct') return;
    e.preventDefault();
    const t = e.changedTouches[0];
    const coords = toDevCoords(t.clientX, t.clientY);
    const dt = Date.now() - dtStartTime;
    const dist = Math.hypot(coords.x - dtStartX, coords.y - dtStartY);
    if (dist < 20 || dt < 120) {{
      postApi('/api/tap', {{ x: dtStartX, y: dtStartY }});
    }} else {{
      postApi('/api/swipe', {{ x1: dtStartX, y1: dtStartY, x2: coords.x, y2: coords.y, duration: Math.max(100, Math.min(600, dt)) }});
    }}
  }}, {{ passive: false }});

  // REST API and Key Dispatchers
  function postApi(endpoint, body) {{
    fetch(endpoint + '?token=' + token, {{
      method: 'POST',
      headers: {{ 'Content-Type': 'application/json' }},
      body: JSON.stringify(body)
    }}).catch(err => console.error(err));
  }}

  function sendKey(code) {{
    postApi('/api/key', {{ key: code }});
    showToast('Key ' + code);
  }}

  function sendTypedText() {{
    const inp = document.getElementById('type-input');
    const val = inp.value;
    if (val) {{
      postApi('/api/text', {{ text: val }});
      inp.value = '';
      showToast('Text sent');
    }}
  }}

  document.getElementById('type-input').addEventListener('keydown', (e) => {{
    if (e.key === 'Enter') sendTypedText();
  }});

  function restartApp() {{
    showToast('Restarting app…');
    postApi('/api/restart_app', {{}});
  }}

  function triggerRebuild() {{
    showToast('Triggering fast rebuild & deploy…');
    postApi('/api/rebuild', {{}});
  }}

  function takeSnapshot() {{
    window.open('/api/screenshot?token=' + token, '_blank');
  }}

  // Mouse Wheel Scrolling on Trackpad and Screen
  function handleWheel(e) {{
    e.preventDefault();
    if (Math.abs(e.deltaY) > 6) {{
      quickScroll(e.deltaY > 0 ? 'down' : 'up');
    }}
  }}
  tpSurface.addEventListener('wheel', handleWheel, {{ passive: false }});
  overlay.addEventListener('wheel', handleWheel, {{ passive: false }});

  let deckVisible = true;
  function toggleDeck() {{
    deckVisible = !deckVisible;
    const d = document.getElementById('deck');
    const btn = document.getElementById('toggle-deck-btn');
    d.style.display = deckVisible ? 'flex' : 'none';
    btn.textContent = deckVisible ? '📱 Max View' : '🎛️ Show Controls';
    showToast(deckVisible ? 'Controls shown' : 'Maximized view active');
    setTimeout(updateCursorVisual, 100);
  }}
</script>
</body>
</html>"""
        self.send_response(200)
        self.send_header("Content-Type", "text/html; charset=utf-8")
        self.send_header("Cache-Control", "no-cache")
        self.end_headers()
        self.wfile.write(html.encode("utf-8"))


def main():
    parser = argparse.ArgumentParser(description="USN Remote Emulator Streamer")
    parser.add_argument("--port", type=int, default=8080, help="Port to listen on")
    parser.add_argument("--host", type=str, default="0.0.0.0", help="Host address")
    args = parser.parse_args()

    get_screen_size()

    worker = threading.Thread(target=screen_capture_worker, daemon=True)
    worker.start()

    server = ThreadedHTTPServer((args.host, args.port), EmulatorRequestHandler)
    logging.info(f"Server started on http://{args.host}:{args.port} (token: {AUTH_TOKEN})")
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        pass
    finally:
        server.server_close()


if __name__ == "__main__":
    main()
