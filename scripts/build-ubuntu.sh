#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"

if ! command -v java >/dev/null 2>&1; then
  echo "JDK 21 or newer is required." >&2
  exit 1
fi

JAVA_MAJOR="$(java -version 2>&1 | awk -F '[".]' '/version/ {print $2; exit}')"
if [[ -z "$JAVA_MAJOR" || "$JAVA_MAJOR" -lt 21 ]]; then
  echo "JDK 21 or newer is required; found Java ${JAVA_MAJOR:-unknown}." >&2
  exit 1
fi

if [[ -z "${ANDROID_HOME:-}" ]]; then
  if [[ -d "$HOME/Android/Sdk" ]]; then
    export ANDROID_HOME="$HOME/Android/Sdk"
  elif [[ -d "$HOME/android-sdk" ]]; then
    export ANDROID_HOME="$HOME/android-sdk"
  else
    echo "Android SDK not found. Install Android command-line tools and set ANDROID_HOME." >&2
    exit 1
  fi
fi
export ANDROID_SDK_ROOT="$ANDROID_HOME"
export PATH="$ANDROID_HOME/platform-tools:$ANDROID_HOME/cmdline-tools/latest/bin:$PATH"

if ! command -v sdkmanager >/dev/null 2>&1; then
  echo "Android command-line tools not found; downloading official Linux tools..."
  TOOLS_TMP="$(mktemp -d)"
  TOOLS_ZIP="$TOOLS_TMP/commandlinetools-linux.zip"
  TOOLS_URL="https://dl.google.com/android/repository/commandlinetools-linux-15859902_latest.zip"
  TOOLS_SHA256="4e4c464f145a7512b57d088ac6c278c03c9eea610886b35a5e0804e74eedf583"
  curl -fL "$TOOLS_URL" -o "$TOOLS_ZIP"
  echo "$TOOLS_SHA256  $TOOLS_ZIP" | sha256sum -c -
  mkdir -p "$ANDROID_HOME/cmdline-tools"
  unzip -q "$TOOLS_ZIP" -d "$TOOLS_TMP"
  rm -rf "$ANDROID_HOME/cmdline-tools/latest"
  mv "$TOOLS_TMP/cmdline-tools" "$ANDROID_HOME/cmdline-tools/latest"
  rm -rf "$TOOLS_TMP"
  export PATH="$ANDROID_HOME/cmdline-tools/latest/bin:$PATH"
fi

# Accept SDK package licenses interactively through the SDK manager's documented mechanism.
# The second invocation handles the normal SIGPIPE exit from `yes` after all prompts are answered.
yes | sdkmanager --licenses >/dev/null 2>&1 || sdkmanager --licenses
sdkmanager "platforms;android-36" "build-tools;36.0.0" "platform-tools"

GRADLE_VERSION="9.6.1"
if command -v gradle >/dev/null 2>&1; then
  GRADLE=(gradle)
else
  TOOLS="$HOME/.local/share/inotify-build-tools"
  DIST="$TOOLS/gradle-$GRADLE_VERSION"
  mkdir -p "$TOOLS"
  if [[ ! -x "$DIST/bin/gradle" ]]; then
    ARCHIVE="$TOOLS/gradle-$GRADLE_VERSION-bin.zip"
    curl -fL "https://services.gradle.org/distributions/gradle-$GRADLE_VERSION-bin.zip" -o "$ARCHIVE"
    unzip -q -o "$ARCHIVE" -d "$TOOLS"
  fi
  GRADLE=("$DIST/bin/gradle")
fi

"${GRADLE[@]}" --no-daemon :app:clean :app:assembleDebug
APK="$ROOT/app/build/outputs/apk/debug/app-debug.apk"
test -s "$APK"
echo
echo "BUILD SUCCESSFUL"
echo "APK: $APK"
