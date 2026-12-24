#!/usr/bin/env bash
# Victorious Framework · saves what VictorLaunch and Android logged, for a bug report.
# Read-only: it reads logs and system state over adb and changes nothing on the phone.
# Usage: plug the phone in with USB debugging on, then run
#   scripts/phone-check/grab-logs.sh
# It writes victorlaunch-logs-<date>/ next to where you run it, plus a .zip of it.
set -u
PKG=com.victorious.launch
OUT="victorlaunch-logs-$(date +%Y%m%d-%H%M%S)"
if ! command -v adb >/dev/null 2>&1; then
  echo "adb is not on PATH. Install Android platform-tools first." >&2
  exit 1
fi
if [ "$(adb get-state 2>/dev/null)" != "device" ]; then
  echo "No phone found. Plug it in, allow USB debugging, then run this again." >&2
  exit 1
fi
mkdir -p "$OUT"
adb shell getprop ro.build.fingerprint > "$OUT/phone.txt"
adb shell dumpsys package "$PKG" | grep -m2 -E 'versionName|lastUpdateTime' >> "$OUT/phone.txt"
adb logcat -d -b all -v threadtime > "$OUT/logcat.txt"
adb shell dumpsys dropbox --print data_app_crash > "$OUT/crashes.txt" 2>/dev/null
adb shell dumpsys dropbox --print data_app_anr > "$OUT/anrs.txt" 2>/dev/null
adb shell dumpsys meminfo "$PKG" > "$OUT/meminfo.txt"
adb shell dumpsys activity processes "$PKG" > "$OUT/activity-processes.txt"
adb shell dumpsys activity services > "$OUT/activity-services.txt"
adb shell dumpsys power > "$OUT/power.txt"
adb shell dumpsys alarm > "$OUT/alarm.txt"
adb shell dumpsys jobscheduler > "$OUT/jobscheduler.txt"
adb shell dumpsys window > "$OUT/window.txt"
echo "VictorLaunch crashes recorded: $(grep -c "Process: $PKG" "$OUT/crashes.txt")"
echo "VictorLaunch ANRs recorded:    $(grep -c "Process: $PKG" "$OUT/anrs.txt")"
echo "Bindings held by VictorLaunch: $(grep -c "AppBindRecord.*$PKG" "$OUT/activity-services.txt")"
command -v zip >/dev/null 2>&1 && zip -qr "$OUT.zip" "$OUT" && echo "Saved $OUT.zip" || echo "Saved $OUT/"
