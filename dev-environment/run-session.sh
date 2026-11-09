#!/usr/bin/env bash
set -e

# Accept environment variables or positional arguments
GITHUB_TOKEN="${1:-${GITHUB_TOKEN}}"
GITHUB_REPOSITORY="${2:-${GITHUB_REPOSITORY}}"
GITHUB_SHA="${3:-${GITHUB_SHA}}"
TOKEN="${4:-${USN_SESSION_TOKEN:-usn-dev-secret}}"

echo "=== Emulator is BOOTED and READY! ==="
adb devices
echo "Android Release Version: $(adb shell getprop ro.build.version.release || echo 'unknown')"

# Locate debug APK
APK="app/build/outputs/apk/debug/app-debug.apk"
if [ ! -f "$APK" ]; then
    echo "Locating debug APK..."
    APK=$(find app/build/outputs/apk/debug -name "*.apk" 2>/dev/null | head -n 1)
fi

if [ -z "$APK" ] || [ ! -f "$APK" ]; then
    echo "ERROR: Debug APK not found!"
    ls -la app/build/outputs/apk/debug/ || true
    exit 1
fi

echo "=== Installing APK: $APK ==="
adb install -r "$APK"

echo "=== Launching Unique Select Notes ==="
adb shell monkey -p com.unique.select.notes -c android.intent.category.LAUNCHER 1
adb shell input keyevent 82 || true

echo "=== Installing Cloudflared tunnel client ==="
curl -sL https://github.com/cloudflare/cloudflared/releases/latest/download/cloudflared-linux-amd64 -o /tmp/cloudflared
sudo install -m 755 /tmp/cloudflared /usr/local/bin/cloudflared

echo "=== Starting Web Streamer on port 8080 ==="
export USN_SESSION_TOKEN="$TOKEN"
python3 dev-environment/server.py --port 8080 &
SERVER_PID=$!
echo "Streamer PID: $SERVER_PID"

echo "=== Starting Cloudflare quick tunnel ==="
cloudflared tunnel --url http://127.0.0.1:8080 --no-autoupdate > /tmp/tunnel.log 2>&1 &
TUNNEL_PID=$!

echo "=== Resolving public HTTPS streaming URL ==="
TUNNEL_URL=""
for i in {1..40}; do
  sleep 2
  TUNNEL_URL=$(grep -o 'https://[a-zA-Z0-9.-]*\.trycloudflare\.com' /tmp/tunnel.log | head -n 1 || true)
  if [ -n "$TUNNEL_URL" ]; then
    break
  fi
done

if [ -z "$TUNNEL_URL" ]; then
  echo "Failed to retrieve Cloudflare tunnel URL. Tunnel log:"
  cat /tmp/tunnel.log
  exit 1
fi

FULL_URL="${TUNNEL_URL}/?token=${TOKEN}"

echo "================================================================="
echo "🎉 INTERACTIVE ANDROID EMULATOR ONLINE!"
echo "👉 PHONE BROWSER URL: ${FULL_URL}"
echo "USN_SESSION_TOKEN=${TOKEN}"
echo "================================================================="

# 1. Publish to GitHub Commit Status for real-time external discovery
if [ -n "$GITHUB_TOKEN" ] && [ -n "$GITHUB_REPOSITORY" ] && [ -n "$GITHUB_SHA" ]; then
  echo "Publishing live preview commit status..."
  curl -s -i -X POST \
    -H "Authorization: token ${GITHUB_TOKEN}" \
    -H "Accept: application/vnd.github.v3+json" \
    "https://api.github.com/repos/${GITHUB_REPOSITORY}/statuses/${GITHUB_SHA}" \
    -d "{\"state\": \"success\", \"target_url\": \"${FULL_URL}\", \"description\": \"Live Stream: ${FULL_URL}\", \"context\": \"usn/live-preview\"}" || true

  echo "Publishing live preview commit comment..."
  curl -s -i -X POST \
    -H "Authorization: token ${GITHUB_TOKEN}" \
    -H "Accept: application/vnd.github.v3+json" \
    "https://api.github.com/repos/${GITHUB_REPOSITORY}/commits/${GITHUB_SHA}/comments" \
    -d "{\"body\": \"📱 **Live Android Preview Online!**\\n\\n👉 [Click here to open on your phone](${FULL_URL})\\n\\nDirect URL: \`${FULL_URL}\`\"}" || true
fi

if [ -n "$GITHUB_STEP_SUMMARY" ]; then
  cat <<EOF >> "$GITHUB_STEP_SUMMARY"
# 📱 Live Android Development Preview

The cloud Android emulator is running and streaming live!

- **Phone Browser Preview URL**: [Open Live Android Stream](${FULL_URL})
- **Direct HTTPS Address**: \`${FULL_URL}\`
- **Session Token**: \`${TOKEN}\`
- **Package**: \`com.unique.select.notes\`
- **In-Place Hot-Reload**: Supported (tap **🚀 Rebuild & Deploy** in browser or run \`tools/usn-session.sh rebuild\`)
EOF
fi

DURATION_MINS="${SESSION_DURATION_MINUTES:-360}"
echo "Session active for up to ${DURATION_MINS} minutes."
MAX_SECONDS=$(( DURATION_MINS * 60 ))
START=$(date +%s)
while [ $(( $(date +%s) - START )) -lt $MAX_SECONDS ]; do
  if ! kill -0 $SERVER_PID 2>/dev/null; then
    echo "Server process exited."
    break
  fi
  sleep 10
done
