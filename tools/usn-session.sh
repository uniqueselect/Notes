#!/usr/bin/env bash
set -e

REPO="uniqueselect/Notes"
BRANCH=$(git rev-parse --abbrev-ref HEAD 2>/dev/null || echo "2.6.1")
SESSION_FILE="/tmp/usn_active_session.json"

function get_workflow_run() {
    gh run list --repo "$REPO" --workflow "interactive-android.yml" --limit 1 --json databaseId,status,conclusion,url --jq '.[0]' 2>/dev/null || echo "{}"
}

function get_session_info() {
    # 1. Check local cached session
    if [ -f "$SESSION_FILE" ]; then
        TUNNEL_URL=$(jq -r '.url // empty' "$SESSION_FILE" 2>/dev/null || true)
        TOKEN=$(jq -r '.token // empty' "$SESSION_FILE" 2>/dev/null || true)
        if [ -n "$TUNNEL_URL" ] && [ -n "$TOKEN" ]; then
            if curl -s -f -m 3 "${TUNNEL_URL}/api/status?token=${TOKEN}" >/dev/null 2>&1; then
                echo "$TUNNEL_URL $TOKEN"
                return 0
            fi
        fi
    fi

    # 2. Query GitHub Commit Statuses on branch 2.6
    STATUS_URL=$(gh api "repos/${REPO}/commits/${BRANCH}/statuses" --jq '.[] | select(.context=="usn/live-preview") | .target_url' 2>/dev/null | head -n 1 || true)
    if [ -n "$STATUS_URL" ]; then
        BASE_URL=$(echo "$STATUS_URL" | cut -d'?' -f1 | sed 's:/*$::')
        TOKEN=$(echo "$STATUS_URL" | grep -o 'token=[a-zA-Z0-9_-]*' | cut -d= -f2 || echo "usn-dev-secret")
        echo "{\"url\": \"$BASE_URL\", \"token\": \"$TOKEN\"}" > "$SESSION_FILE"
        echo "$BASE_URL $TOKEN"
        return 0
    fi

    # 3. Query GitHub Commit Comments on branch 2.6
    COMMENT_URL=$(gh api "repos/${REPO}/commits/${BRANCH}/comments" --jq '.[-1].body' 2>/dev/null | grep -o 'https://[a-zA-Z0-9.-]*\.trycloudflare\.com[^ "]*' | head -n 1 || true)
    if [ -n "$COMMENT_URL" ]; then
        BASE_URL=$(echo "$COMMENT_URL" | cut -d'?' -f1 | sed 's:/*$::')
        TOKEN=$(echo "$COMMENT_URL" | grep -o 'token=[a-zA-Z0-9_-]*' | cut -d= -f2 || echo "usn-dev-secret")
        echo "{\"url\": \"$BASE_URL\", \"token\": \"$TOKEN\"}" > "$SESSION_FILE"
        echo "$BASE_URL $TOKEN"
        return 0
    fi

    return 1
}

case "$1" in
    start)
        echo "=== Starting Interactive Android Session on branch $BRANCH ==="
        RUN_INFO=$(get_workflow_run)
        STATUS=$(echo "$RUN_INFO" | jq -r '.status // empty')
        if [ "$STATUS" = "in_progress" ] || [ "$STATUS" = "queued" ]; then
            echo "Session is already running (Run ID: $(echo "$RUN_INFO" | jq -r '.databaseId'))"
        else
            echo "Triggering interactive-android.yml workflow..."
            # Trigger via push commit or dispatch
            git commit --allow-empty -m "Trigger interactive Android emulator session"
            git push origin "$BRANCH"
            echo "Workflow triggered via git push to $BRANCH."
        fi
        echo "Waiting for live tunnel URL..."
        for i in {1..40}; do
            sleep 6
            if SESS=$(get_session_info); then
                URL=$(echo "$SESS" | cut -d' ' -f1)
                TOKEN=$(echo "$SESS" | cut -d' ' -f2)
                echo "SUCCESS: Interactive Android session online!"
                echo "Browser URL: ${URL}/?token=${TOKEN}"
                exit 0
            fi
            echo -n "."
        done
        echo "Session startup in progress. Run '$0 url' shortly to retrieve the preview link."
        ;;

    url)
        if SESS=$(get_session_info); then
            URL=$(echo "$SESS" | cut -d' ' -f1)
            TOKEN=$(echo "$SESS" | cut -d' ' -f2)
            echo "=========================================================="
            echo "📱 OPEN THIS URL IN YOUR PHONE BROWSER:"
            echo "👉 ${URL}/?token=${TOKEN}"
            echo "=========================================================="
        else
            echo "No active session detected. Start one with: $0 start"
            exit 1
        fi
        ;;

    status)
        if SESS=$(get_session_info); then
            URL=$(echo "$SESS" | cut -d' ' -f1)
            TOKEN=$(echo "$SESS" | cut -d' ' -f2)
            curl -s "${URL}/api/status?token=${TOKEN}" | jq .
        else
            echo "No active session. Run '$0 start'."
            exit 1
        fi
        ;;

    screenshot)
        OUT="${2:-/tmp/usn_screenshot.png}"
        if SESS=$(get_session_info); then
            URL=$(echo "$SESS" | cut -d' ' -f1)
            TOKEN=$(echo "$SESS" | cut -d' ' -f2)
            curl -s "${URL}/api/screenshot?token=${TOKEN}" -o "$OUT"
            echo "Screenshot saved to $OUT"
            ls -lh "$OUT"
        else
            echo "No active session."
            exit 1
        fi
        ;;

    rebuild)
        if SESS=$(get_session_info); then
            URL=$(echo "$SESS" | cut -d' ' -f1)
            TOKEN=$(echo "$SESS" | cut -d' ' -f2)
            echo "Triggering in-place git pull & gradle rebuild on runner..."
            curl -s -X POST "${URL}/api/rebuild?token=${TOKEN}" | jq .
        else
            echo "No active session."
            exit 1
        fi
        ;;

    restart)
        if SESS=$(get_session_info); then
            URL=$(echo "$SESS" | cut -d' ' -f1)
            TOKEN=$(echo "$SESS" | cut -d' ' -f2)
            curl -s -X POST "${URL}/api/restart_app?token=${TOKEN}" | jq .
        else
            echo "No active session."
            exit 1
        fi
        ;;

    tap)
        X="${2:-540}"
        Y="${3:-1200}"
        if SESS=$(get_session_info); then
            URL=$(echo "$SESS" | cut -d' ' -f1)
            TOKEN=$(echo "$SESS" | cut -d' ' -f2)
            curl -s -X POST "${URL}/api/tap?token=${TOKEN}" -H "Content-Type: application/json" -d "{\"x\": $X, \"y\": $Y}" | jq .
        fi
        ;;

    swipe)
        X1="${2:-540}"
        Y1="${3:-1600}"
        X2="${4:-540}"
        Y2="${5:-600}"
        DUR="${6:-300}"
        if SESS=$(get_session_info); then
            URL=$(echo "$SESS" | cut -d' ' -f1)
            TOKEN=$(echo "$SESS" | cut -d' ' -f2)
            curl -s -X POST "${URL}/api/swipe?token=${TOKEN}" -H "Content-Type: application/json" -d "{\"x1\": $X1, \"y1\": $Y1, \"x2\": $X2, \"y2\": $Y2, \"duration\": $DUR}" | jq .
        fi
        ;;

    key)
        CODE="${2:-3}"
        if SESS=$(get_session_info); then
            URL=$(echo "$SESS" | cut -d' ' -f1)
            TOKEN=$(echo "$SESS" | cut -d' ' -f2)
            curl -s -X POST "${URL}/api/key?token=${TOKEN}" -H "Content-Type: application/json" -d "{\"key\": $CODE}" | jq .
        fi
        ;;

    text)
        TXT="$2"
        if SESS=$(get_session_info); then
            URL=$(echo "$SESS" | cut -d' ' -f1)
            TOKEN=$(echo "$SESS" | cut -d' ' -f2)
            curl -s -X POST "${URL}/api/text?token=${TOKEN}" -H "Content-Type: application/json" -d "{\"text\": \"$TXT\"}" | jq .
        fi
        ;;

    logcat)
        LINES="${2:-100}"
        if SESS=$(get_session_info); then
            URL=$(echo "$SESS" | cut -d' ' -f1)
            TOKEN=$(echo "$SESS" | cut -d' ' -f2)
            curl -s "${URL}/api/logcat?token=${TOKEN}&lines=${LINES}" | jq -r .logs
        fi
        ;;

    stop)
        if SESS=$(get_session_info); then
            URL=$(echo "$SESS" | cut -d' ' -f1)
            TOKEN=$(echo "$SESS" | cut -d' ' -f2)
            curl -s -X POST "${URL}/api/stop?token=${TOKEN}" || true
            rm -f "$SESSION_FILE"
            echo "Session termination requested."
        fi
        RUN_ID=$(gh run list --repo "$REPO" --workflow "interactive-android.yml" --limit 1 --json databaseId --jq '.[0].databaseId' 2>/dev/null || true)
        if [ -n "$RUN_ID" ] && [ "$RUN_ID" != "null" ]; then
            gh run cancel "$RUN_ID" --repo "$REPO" 2>/dev/null || true
            echo "Cancelled GitHub Actions run $RUN_ID."
        fi
        ;;

    *)
        echo "Usage: $0 {start|url|status|screenshot|rebuild|restart|tap|swipe|key|text|logcat|stop}"
        exit 1
        ;;
esac
