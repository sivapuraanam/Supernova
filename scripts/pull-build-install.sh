#!/usr/bin/env bash
#
# Update the notification-classification branch, build the debug APK locally,
# and install it on the connected Android device.
#
# Run from any directory inside the Supernova checkout:
#   bash scripts/pull-build-install.sh

set -euo pipefail

BRANCH="notification-classification"
PACKAGE="com.supernova.launcher.debug"
APK_RELATIVE="app/build/outputs/apk/debug/app-debug.apk"
ADB_SERVER_SOCKET="tcp:localhost:5037"
export ADB_SERVER_SOCKET

fail() {
  printf 'ERROR: %s\n' "$*" >&2
  exit 1
}

command -v git >/dev/null 2>&1 || fail "git is not installed."
command -v java >/dev/null 2>&1 || fail "Java is not installed. Install JDK 17."

ROOT="$(git rev-parse --show-toplevel 2>/dev/null)" || fail "Run this script inside the Supernova Git checkout."
cd "$ROOT"

CURRENT_BRANCH="$(git branch --show-current)"
[[ "$CURRENT_BRANCH" == "$BRANCH" ]] || fail "Expected branch '$BRANCH', but the checkout is on '$CURRENT_BRANCH'."

if [[ -n "$(git status --porcelain)" ]]; then
  fail "The working tree has local changes. Commit or stash them before updating."
fi

printf '\n==> Updating %s from origin\n' "$BRANCH"
git pull --ff-only origin "$BRANCH"

printf '\n==> Building debug APK\n'
./gradlew --no-daemon assembleDebug

APK="$ROOT/$APK_RELATIVE"
[[ -s "$APK" ]] || fail "Build completed but APK was not found at $APK."

# Use Ubuntu's ARM64-compatible ADB client, connected to the ADB server
# already running as root. This reuses root's wireless authorization without
# requiring the developer account to know or enter the root password.
if [[ -x /usr/bin/adb ]]; then
  ADB=/usr/bin/adb
elif [[ -x /usr/lib/android-sdk/platform-tools/adb ]]; then
  ADB=/usr/lib/android-sdk/platform-tools/adb
else
  fail "Ubuntu ADB was not found. Install android-sdk-platform-tools."
fi

printf '\n==> Checking the connected phone\n'
DEVICE_OUTPUT="$("$ADB" devices)" || fail "Could not contact the ADB server at $ADB_SERVER_SOCKET. Make sure the root-owned ADB server is running."
DEVICE_COUNT="$(printf '%s\n' "$DEVICE_OUTPUT" | awk 'NR > 1 && $2 == "device" { count++ } END { print count+0 }')"
[[ "$DEVICE_COUNT" -eq 1 ]] || fail "Expected exactly one online ADB device; found $DEVICE_COUNT. Reconnect the phone and retry."

printf '\n==> Installing debug APK\n'
"$ADB" install -t -r "$APK"

printf '\nInstalled successfully: %s\n' "$PACKAGE"
