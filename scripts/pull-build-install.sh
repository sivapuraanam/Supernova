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
APK="app/build/outputs/apk/debug/app-debug.apk"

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

[[ -s "$APK" ]] || fail "Build completed but APK was not found at $APK."

# Prefer the distro ADB binary. Some Android SDK platform-tools binaries
# downloaded for x86-64 cannot execute in the ARM64 proot environment.
if [[ -x /usr/bin/adb ]]; then
  ADB=/usr/bin/adb
elif command -v adb >/dev/null 2>&1; then
  ADB="$(command -v adb)"
else
  fail "ADB was not found. Install the Ubuntu android-sdk-platform-tools package."
fi

# Use the already-running local ADB server, which may have been started as
# root and holds the phone's existing wireless-debugging authorization.
export ADB_SERVER_SOCKET="${ADB_SERVER_SOCKET:-tcp:127.0.0.1:5037}"

DEVICE_COUNT="$("$ADB" devices | awk 'NR > 1 && $2 == "device" { count++ } END { print count+0 }')"
[[ "$DEVICE_COUNT" -eq 1 ]] || fail "Expected exactly one online ADB device; found $DEVICE_COUNT. Reconnect the phone and run this script again."

printf '\n==> Installing %s\n' "$APK"
"$ADB" install -t -r "$APK"

printf '\nInstalled successfully: %s\n' "$PACKAGE"
