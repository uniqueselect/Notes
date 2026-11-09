#!/usr/bin/env python3
"""
Interactive Android Emulator Web Streamer and AI Control Gateway.
Serves a mobile-friendly browser interface for live streaming, touch/swipe interaction,
and provides REST APIs for AI automated inspection, logcat, and hot-reload APK deployment.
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
    # Physical size: 1080x2400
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
    """Continuous background worker capturing display frames at ~10-15 fps."""
    global latest_frame, is_running
    logging.info("Starting screen capture worker thread...")
    while is_running:
        frame = capture_frame()
        if frame:
            with frame_lock:
                latest_frame = frame
                frame_cond.notify_all()
        time.sleep(0.08)  # ~12.5 fps balance between CPU & smooth interaction


class ThreadedHTTPServer(ThreadingMixIn, HTTPServer):
    daemon_threads = True


class EmulatorRequestHandler(BaseHTTPRequestHandler):
    def log_message(self, format, *args):
        # Suppress routine HTTP request logging to keep output clean
        pass

    def check_auth(self):
        query = parse_qs(urlparse(self.path).query)
        token = query.get("token", [None])[0]
        header_token = self.headers.get("X-Session-Token")
        if token == AUTH_TOKEN or header_token == AUTH_TOKEN:
            return True
        # Check Authorization header: Bearer <token>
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

        if path == "/" or path == "/index.html":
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
            # Escape spaces and shell special characters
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
            self.handle_rebuild()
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
            self.send_response(500)
            self.end_headers()

    def handle_status(self):
        top_activity = run_adb(["shell", "dumpsys", "activity", "activities"]).splitlines()
        top_act_name = "unknown"
        for line in top_activity:
            if "topResumedActivity" in line or "mResumedActivity" in line:
                top_act_name = line.strip()
                break

        installed_ver = run_adb(["shell", "dumpsys", "package", PACKAGE_NAME]).splitlines()
        version_name = "not installed"
        for line in installed_ver:
            if "versionName=" in line:
                version_name = line.split("versionName=")[-1].strip()
                break

        uptime = run_adb(["shell", "uptime"])
        self.send_json({
            "status": "online",
            "package": PACKAGE_NAME,
            "version": version_name,
            "topActivity": top_act_name,
            "screen": {"width": SCREEN_WIDTH, "height": SCREEN_HEIGHT},
            "uptime": uptime,
            "buildInProgress": build_in_progress,
        })

    def handle_logcat(self, parsed):
        query = parse_qs(parsed.query)
        lines = int(query.get("lines", [150])[0])
        tag = query.get("tag", [None])[0]
        cmd = ["logcat", "-d", "-t", str(lines)]
        if tag:
            cmd.extend(["-s", tag])
        log_output = run_adb(cmd, timeout=8)
        self.send_json({"status": "ok", "lines": lines, "logs": log_output})

    def handle_ui_hierarchy(self):
        run_adb(["shell", "uiautomator", "dump", "/sdcard/window_dump.xml"], timeout=10)
        xml = run_adb(["shell", "cat", "/sdcard/window_dump.xml"], timeout=10)
        self.send_json({"status": "ok", "hierarchy": xml})

    def handle_rebuild(self):
        global build_in_progress, build_log
        if build_in_progress:
            self.send_json({"status": "busy", "message": "Build already in progress."})
            return

        def rebuild_job():
            global build_in_progress, build_log
            build_in_progress = True
            logging.info("Starting in-place git pull & gradle assembleDebug...")
            try:
                p1 = subprocess.run(["git", "pull", "origin", "2.6"], capture_output=True, text=True, timeout=60)
                build_log = f"=== Git Pull ===\n{p1.stdout}\n{p1.stderr}\n"
                p2 = subprocess.run(["gradle", "--no-daemon", ":app:assembleDebug"], capture_output=True, text=True, timeout=300)
                build_log += f"=== Gradle AssembleDebug ===\n{p2.stdout}\n{p2.stderr}\n"
                if p2.returncode == 0:
                    apk_path = "app/build/outputs/apk/debug/app-debug.apk"
                    if os.path.exists(apk_path):
                        inst = subprocess.run(["adb", "install", "-r", apk_path], capture_output=True, text=True, timeout=60)
                        build_log += f"=== ADB Install ===\n{inst.stdout}\n{inst.stderr}\n"
                        subprocess.run(["adb", "shell", "monkey", "-p", PACKAGE_NAME, "-c", "android.intent.category.LAUNCHER", "1"], timeout=10)
                        build_log += "=== App Relaunched Successfully ==="
            except Exception as e:
                build_log += f"\nERROR: {e}\n"
            finally:
                build_in_progress = False

        threading.Thread(target=rebuild_job).start()
        self.send_json({"status": "started", "message": "Rebuild and redeploy task started in background."})

    def handle_deploy(self, apk_bytes):
        temp_apk = "/tmp/uploaded_app.apk"
        with open(temp_apk, "wb") as f:
            f.write(apk_bytes)
        inst = run_adb(["install", "-r", temp_apk])
        run_adb(["shell", "monkey", "-p", PACKAGE_NAME, "-c", "android.intent.category.LAUNCHER", "1"])
        self.send_json({"status": "ok", "action": "deploy", "result": inst})

    def handle_index(self):
        """Serves the responsive, mobile-first interactive preview web application."""
        html = f"""<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1, maximum-scale=1, user-scalable=no, viewport-fit=cover">
<title>Unique Select Notes — Live Android Preview</title>
<style>
  * {{ box-sizing: border-box; margin: 0; padding: 0; -webkit-tap-highlight-color: transparent; }}
  body {{
    background: #101418;
    color: #e0e4eb;
    font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, Helvetica, Arial, sans-serif;
    display: flex;
    flex-direction: column;
    height: 100vh;
    height: 100dvh;
    overflow: hidden;
  }}
  header {{
    background: #1b2028;
    padding: 8px 14px;
    display: flex;
    align-items: center;
    justify-content: space-between;
    border-bottom: 1px solid #2a3240;
    font-size: 13px;
    font-weight: 600;
  }}
  .badge {{
    background: #2e7d32;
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
    background: #a5d6a7;
    border-radius: 50%;
    animation: blink 1.2s infinite ease-in-out;
  }}
  @keyframes blink {{ 0%, 100% {{ opacity: 1; }} 50% {{ opacity: 0.3; }} }}

  #screen-container {{
    flex: 1;
    display: flex;
    justify-content: center;
    align-items: center;
    background: #000;
    position: relative;
    overflow: hidden;
    touch-action: none;
  }}
  #android-screen {{
    max-width: 100%;
    max-height: 100%;
    object-fit: contain;
    user-select: none;
    pointer-events: auto;
    border-radius: 4px;
    box-shadow: 0 4px 20px rgba(0,0,0,0.8);
  }}
  #touch-overlay {{
    position: absolute;
    cursor: pointer;
  }}

  /* Bottom Controls Toolbar */
  #controls {{
    background: #1b2028;
    border-top: 1px solid #2a3240;
    display: flex;
    flex-direction: column;
    padding-bottom: env(safe-area-inset-bottom, 8px);
  }}
  .action-row {{
    display: flex;
    align-items: center;
    justify-content: space-around;
    padding: 6px 10px;
    gap: 8px;
  }}
  .btn {{
    background: #262f3d;
    border: 1px solid #364254;
    color: #e0e4eb;
    padding: 8px 12px;
    border-radius: 8px;
    font-size: 13px;
    font-weight: 500;
    cursor: pointer;
    display: flex;
    align-items: center;
    justify-content: center;
    gap: 6px;
    flex: 1;
    transition: all 0.15s ease;
  }}
  .btn:active {{ background: #3d4d63; transform: scale(0.97); }}
  .btn-primary {{ background: #00897b; border-color: #00bfa5; color: white; }}
  .btn-primary:active {{ background: #00796b; }}

  .nav-bar {{
    display: flex;
    justify-content: space-around;
    padding: 10px 24px;
    background: #141820;
    border-top: 1px solid #222936;
  }}
  .nav-btn {{
    background: transparent;
    border: none;
    color: #90a4ae;
    font-size: 22px;
    cursor: pointer;
    padding: 4px 16px;
    border-radius: 6px;
  }}
  .nav-btn:active {{ color: #ffffff; background: #263238; }}

  /* Quick Input bar */
  #input-bar {{
    display: flex;
    padding: 6px 10px;
    gap: 6px;
    background: #171d26;
    border-top: 1px solid #252e3d;
  }}
  #type-input {{
    flex: 1;
    background: #212936;
    border: 1px solid #364254;
    color: #fff;
    padding: 6px 12px;
    border-radius: 6px;
    font-size: 14px;
    outline: none;
  }}
  #status-toast {{
    position: fixed;
    top: 50px;
    left: 50%;
    transform: translateX(-50%);
    background: rgba(18, 24, 33, 0.92);
    color: #a5d6a7;
    padding: 6px 16px;
    border-radius: 20px;
    font-size: 12px;
    border: 1px solid #2e7d32;
    pointer-events: none;
    opacity: 0;
    transition: opacity 0.3s ease;
    z-index: 100;
  }}
</style>
</head>
<body>
  <header>
    <div>Unique Select Notes <span style="font-weight:400;color:#90a4ae;">Live Cloud Emulator</span></div>
    <div class="badge"><div class="pulse"></div> LIVE</div>
  </header>

  <div id="screen-container">
    <img id="android-screen" src="/stream?token={AUTH_TOKEN}" alt="Android Screen Stream">
    <div id="touch-overlay"></div>
  </div>

  <div id="controls">
    <div id="input-bar">
      <input type="text" id="type-input" placeholder="Type text into emulator…">
      <button class="btn btn-primary" style="flex:0 0 auto;" onclick="sendTypedText()">Send</button>
      <button class="btn" style="flex:0 0 auto;" onclick="sendKey(67)">⌫</button>
      <button class="btn" style="flex:0 0 auto;" onclick="sendKey(66)">⏎</button>
    </div>

    <div class="action-row">
      <button class="btn btn-primary" onclick="triggerRebuild()">🚀 Rebuild & Deploy</button>
      <button class="btn" onclick="restartApp()">🔄 Restart App</button>
      <button class="btn" onclick="clearAppData()">🧹 Clear Data</button>
      <button class="btn" onclick="takeSnapshot()">📸 Snapshot</button>
    </div>

    <div class="nav-bar">
      <button class="nav-btn" onclick="sendKey(4)" title="Back">◁</button>
      <button class="nav-btn" onclick="sendKey(3)" title="Home">○</button>
      <button class="nav-btn" onclick="sendKey(187)" title="Recents">▢</button>
    </div>
  </div>

  <div id="status-toast"></div>

<script>
  const token = "{AUTH_TOKEN}";
  const img = document.getElementById('android-screen');
  const overlay = document.getElementById('touch-overlay');
  const toast = document.getElementById('status-toast');

  const DEV_WIDTH = {SCREEN_WIDTH};
  const DEV_HEIGHT = {SCREEN_HEIGHT};

  function showToast(msg) {{
    toast.textContent = msg;
    toast.style.opacity = '1';
    setTimeout(() => {{ toast.style.opacity = '0'; }}, 2000);
  }}

  function updateOverlaySize() {{
    const rect = img.getBoundingClientRect();
    overlay.style.width = rect.width + 'px';
    overlay.style.height = rect.height + 'px';
    overlay.style.left = rect.left + 'px';
    overlay.style.top = rect.top + 'px';
  }}
  img.onload = updateOverlaySize;
  window.onresize = updateOverlaySize;

  let touchStartX = 0, touchStartY = 0, touchStartTime = 0;

  function toDevCoords(clientX, clientY) {{
    const rect = overlay.getBoundingClientRect();
    const relX = (clientX - rect.left) / rect.width;
    const relY = (clientY - rect.top) / rect.height;
    return {{
      x: Math.round(Math.max(0, Math.min(1, relX)) * DEV_WIDTH),
      y: Math.round(Math.max(0, Math.min(1, relY)) * DEV_HEIGHT)
    }};
  }}

  overlay.addEventListener('touchstart', (e) => {{
    e.preventDefault();
    const t = e.touches[0];
    const coords = toDevCoords(t.clientX, t.clientY);
    touchStartX = coords.x;
    touchStartY = coords.y;
    touchStartTime = Date.now();
  }}, {{ passive: false }});

  overlay.addEventListener('touchend', (e) => {{
    e.preventDefault();
    const t = e.changedTouches[0];
    const coords = toDevCoords(t.clientX, t.clientY);
    const dt = Date.now() - touchStartTime;
    const dist = Math.hypot(coords.x - touchStartX, coords.y - touchStartY);

    if (dist < 20 || dt < 120) {{
      // Tap
      postApi('/api/tap', {{ x: touchStartX, y: touchStartY }});
    }} else {{
      // Swipe
      postApi('/api/swipe', {{ x1: touchStartX, y1: touchStartY, x2: coords.x, y2: coords.y, duration: Math.max(100, Math.min(600, dt)) }});
    }}
  }}, {{ passive: false }});

  // Mouse fallback for desktop testing
  let mouseDown = false;
  overlay.addEventListener('mousedown', (e) => {{
    mouseDown = true;
    const coords = toDevCoords(e.clientX, e.clientY);
    touchStartX = coords.x;
    touchStartY = coords.y;
    touchStartTime = Date.now();
  }});

  overlay.addEventListener('mouseup', (e) => {{
    if (!mouseDown) return;
    mouseDown = false;
    const coords = toDevCoords(e.clientX, e.clientY);
    const dt = Date.now() - touchStartTime;
    const dist = Math.hypot(coords.x - touchStartX, coords.y - touchStartY);
    if (dist < 15) {{
      postApi('/api/tap', {{ x: touchStartX, y: touchStartY }});
    }} else {{
      postApi('/api/swipe', {{ x1: touchStartX, y1: touchStartY, x2: coords.x, y2: coords.y, duration: Math.max(120, dt) }});
    }}
  }});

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
    if (e.key === 'Enter') {{
      sendTypedText();
    }}
  }});

  function restartApp() {{
    showToast('Restarting app…');
    postApi('/api/restart_app', {{}});
  }}

  function clearAppData() {{
    if (confirm('Clear app data and relaunch?')) {{
      showToast('Clearing app data…');
      postApi('/api/clear_data', {{}});
    }}
  }}

  function triggerRebuild() {{
    showToast('Starting in-place rebuild…');
    postApi('/api/rebuild', {{}});
  }}

  function takeSnapshot() {{
    window.open('/api/screenshot?token=' + token, '_blank');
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

    # Start background screen capture worker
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
