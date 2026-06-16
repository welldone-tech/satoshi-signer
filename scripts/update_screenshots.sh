#!/usr/bin/env bash
#
# Regenerate the README screenshots (docs/screenshots/*.png) from the real
# Compose UI on a connected device or emulator.
#
# How it works:
#   1. Installs the debug app + androidTest APKs (persistently — unlike
#      `connectedDebugAndroidTest`, which uninstalls afterward and would take
#      the captured files with it).
#   2. Runs ONLY ReadmeScreenshotTest via `am instrument`. That test renders
#      each README screen from TestFixtures and writes a PNG to the app's
#      internal files dir.
#   3. Pulls each PNG with `run-as` (the adb `shell` user can't read app dirs
#      on modern Android, but `run-as` can on a debuggable build).
#   4. Downscales each to 576px wide with `sips` (built into macOS) and writes
#      it into docs/screenshots/.
#
# Usage:
#   scripts/update_screenshots.sh
#
# Requires: a connected, UNLOCKED device/emulator (adb) and macOS `sips`.
set -euo pipefail

REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$REPO_ROOT"

APP_ID="com.remotesigner.debug"
TEST_PKG="com.remotesigner.debug.test"
RUNNER="androidx.test.runner.AndroidJUnitRunner"
TEST_CLASS="com.remotesigner.ReadmeScreenshotTest"
DEVICE_DIR="files/screenshots"          # relative to the app's internal dir (run-as)
OUT_DIR="$REPO_ROOT/docs/screenshots"
TARGET_WIDTH=576

# The screens ReadmeScreenshotTest captures. These are also the README basenames.
SCREENS=(main_screen transaction_details passphrase_prompt signed_screen encrypt_passphrase)

log() { printf '\033[1;34m==>\033[0m %s\n' "$*"; }
die() { printf '\033[1;31mError:\033[0m %s\n' "$*" >&2; exit 1; }

command -v adb  >/dev/null 2>&1 || die "adb not found on PATH."
command -v sips >/dev/null 2>&1 || die "sips not found (expected on macOS). Install ImageMagick and adapt the resize step for other platforms."

# --- device checks -----------------------------------------------------------
device_count="$(adb devices | grep -cw "device" || true)"
[ "$device_count" -ge 1 ] || die "No device/emulator connected (check 'adb devices')."
[ "$device_count" -le 1 ] || die "More than one device connected; disconnect extras or set ANDROID_SERIAL."

adb shell input keyevent KEYCODE_WAKEUP >/dev/null 2>&1 || true
if adb shell dumpsys window 2>/dev/null | grep -q "isKeyguardShowing=true"; then
    die "Device is locked. Unlock it (the capture needs window focus), then re-run."
fi

# --- build + install (persistent) --------------------------------------------
log "Installing debug app + androidTest APKs..."
./gradlew --console=plain installDebug installDebugAndroidTest

adb shell pm list instrumentation 2>/dev/null | grep -q "$TEST_PKG/$RUNNER" \
    || die "Instrumentation $TEST_PKG/$RUNNER not found after install."

# --- run only the screenshot test --------------------------------------------
log "Capturing screens via ${TEST_CLASS}..."
adb shell run-as "$APP_ID" rm -rf "$DEVICE_DIR" >/dev/null 2>&1 || true
instr_out="$(adb shell am instrument -w -r -e class "$TEST_CLASS" "$TEST_PKG/$RUNNER" 2>&1)"
echo "$instr_out" | grep -q "FAILURES\!\!\!" && { echo "$instr_out"; die "Instrumentation reported test failures."; }
echo "$instr_out" | grep -Eq "OK \([0-9]+ test" || { echo "$instr_out"; die "Instrumentation did not report success."; }

# --- pull + downscale ---------------------------------------------------------
TMP_DIR="$(mktemp -d)"
trap 'rm -rf "$TMP_DIR"' EXIT
mkdir -p "$OUT_DIR"

log "Pulling and downscaling to ${TARGET_WIDTH}px wide -> docs/screenshots/"
for name in "${SCREENS[@]}"; do
    adb exec-out run-as "$APP_ID" cat "$DEVICE_DIR/$name.png" > "$TMP_DIR/$name.png" \
        || die "Failed to read $name.png from device (did the test capture it?)."
    [ -s "$TMP_DIR/$name.png" ] || die "$name.png pulled empty."
    sips --resampleWidth "$TARGET_WIDTH" "$TMP_DIR/$name.png" --out "$OUT_DIR/$name.png" >/dev/null
    printf '   - %s\n' "docs/screenshots/$name.png"
done

log "Done. Review the updated screenshots and commit them."
