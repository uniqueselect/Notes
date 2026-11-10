#!/usr/bin/env bash
# tools/live-dev-watch.sh
# Instant Live Development File Watcher for Unique Select Notes
# Automatically detects source changes, commits, pushes, and triggers
# in-place hot-reload inside the running cloud emulator.

set -e

BRANCH="${1:-2.6}"
APP_SRC_DIR="app/src"

echo "================================================================="
echo "⚡ Unique Select Notes — Instant Live Development Watcher"
echo "Watching: ${APP_SRC_DIR} on branch ${BRANCH}"
echo "================================================================="

# Check session URL and token
function get_session() {
    ./tools/usn-session.sh status >/dev/null 2>&1
}

# Python fallback file watcher (zero dependencies, works on any Linux system)
python3 - <<EOF
import os
import sys
import time
import subprocess

WATCH_DIR = "${APP_SRC_DIR}"
BRANCH = "${BRANCH}"
LAST_MTIMES = {}

def get_mtimes():
    mtimes = {}
    for root, _, files in os.walk(WATCH_DIR):
        for f in files:
            if f.endswith((".kt", ".java", ".xml", ".gradle.kts")):
                full = os.path.join(root, f)
                try:
                    mtimes[full] = os.path.getmtime(full)
                except OSError:
                    pass
    return mtimes

print(f"👀 Watching {WATCH_DIR} for source edits... (Press Ctrl+C to stop)")
LAST_MTIMES = get_mtimes()

while True:
    try:
        time.sleep(1.0)
        current = get_mtimes()
        changed = []
        for path, mt in current.items():
            if path not in LAST_MTIMES or LAST_MTIMES[path] != mt:
                changed.append(os.path.basename(path))
        for path in LAST_MTIMES:
            if path not in current:
                changed.append(os.path.basename(path))

        if changed:
            LAST_MTIMES = current
            print(f"\n🔄 Detected change in: {', '.join(changed[:3])}")
            print("🚀 Pushing update to branch " + BRANCH + "...")
            subprocess.run(["git", "add", "app/src/"], check=False)
            commit_msg = f"Live update: {', '.join(changed[:2])}"
            subprocess.run(["git", "commit", "-m", commit_msg], check=False)
            subprocess.run(["git", "push", "origin", BRANCH], check=False)

            print("⚡ Triggering in-place hot-reload on cloud emulator...")
            p = subprocess.run(["./tools/usn-session.sh", "rebuild"], capture_output=True, text=True)
            print(p.stdout.strip())
            print("✅ Hot-reload triggered. Watching for more edits...\n")
    except KeyboardInterrupt:
        print("\nWatcher stopped.")
        break
    except Exception as e:
        print(f"Warning: {e}")
        time.sleep(2.0)
EOF
