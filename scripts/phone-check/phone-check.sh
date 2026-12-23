#!/usr/bin/env bash
# VictorLaunch phone check helper (Victorious Framework).
# Read-only: it reads package info, users, settings and logs over adb and tries one
# Island launch that Android must refuse. It installs, removes and changes nothing.
# Usage: plug the phone in with USB debugging on, then run
#   scripts/phone-check/phone-check.sh
# It prints a report and saves the same text to phone-check-<date>.txt here.
set -u

PKG=com.victorious.launch
CTRL=ai.droidcommand.app
PERM=com.victorious.launch.permission.ISLAND_COMMAND
OUT="phone-check-$(date +%Y%m%d-%H%M%S).txt"

if ! command -v adb >/dev/null 2>&1; then
  echo "adb is not on PATH. Install Android platform-tools first." >&2
  exit 1
fi
if [ "$(adb get-state 2>/dev/null)" != "device" ]; then
  echo "No phone found. Plug it in, allow USB debugging, then run this again." >&2
  exit 1
fi

{
  echo "VictorLaunch phone check, $(date -u +%Y-%m-%dT%H:%M:%SZ)"
  echo "Phone: $(adb shell getprop ro.product.model | tr -d '\r'), Android $(adb shell getprop ro.build.version.release | tr -d '\r')"
  echo

  echo "== 1. Installed versions =="
  for p in "$PKG" "$CTRL"; do
    v=$(adb shell dumpsys package "$p" | tr -d '\r' | grep -m1 'versionName=' | sed 's/^ *//')
    echo "$p: ${v:-not installed}"
  done
  echo

  echo "== 2. Island permission is signature-only =="
  prot=$(adb shell dumpsys package "$PKG" | tr -d '\r' | grep -A8 "Permission \[$PERM\]" | grep -m1 -o 'prot=[a-z|]*')
  echo "${prot:-permission not found (is this build older than PR #70?)}"
  echo "Pass: prot=signature"
  echo

  echo "== 2b. Who owns each profile =="
  adb shell dumpsys device_policy | tr -d '\r' | grep -i 'profile owner\|device owner\|admin=Component' | sed 's/^ */  /' | head -n 10
  echo "VictorLaunch owns a profile only if a line names $PKG/.island.IslandAdminReceiver."
  echo

  echo "== 3. Island launch from adb must be refused =="
  users=$(adb shell pm list users | tr -d '\r' | sed -n 's/.*UserInfo{\([0-9]*\):.*/\1/p' | grep -v '^0$')
  if [ -z "$users" ]; then
    echo "No work profile on this phone. Skipped."
  else
    for u in $users; do
      echo "user $u:"
      # No command extra: even if Android let it through, there is nothing to run.
      adb shell am start --user "$u" -a com.victorious.launch.action.ISLAND_CMD \
        -n "$PKG/.island.IslandActionActivity" 2>&1 | tr -d '\r' | grep -i -m2 'denial\|security\|error\|starting' \
        || echo "(no output)"
    done
    echo "Pass: each line says Permission Denial / SecurityException, or that the activity"
    echo "can't be resolved (VictorLaunch isn't installed in that profile, so there is nothing to reach)."
  fi
  echo

  echo "== 4. Bridge lines from VictorLaunch (last 20) =="
  adb logcat -d -s VictorLaunchAudit:I | tail -n 20
  echo

  echo "== 5. Settings per app: current values =="
  if adb shell dumpsys package "$PKG" | tr -d '\r' | grep -q 'android.permission.WRITE_SECURE_SETTINGS: granted=true'; then
    echo "WRITE_SECURE_SETTINGS: granted"
  else
    echo "WRITE_SECURE_SETTINGS: not granted"
  fi
  for k in development_settings_enabled adb_enabled adb_wifi_enabled window_animation_scale \
    transition_animation_scale animator_duration_scale stay_on_while_plugged_in heads_up_notifications_enabled; do
    echo "$k=$(adb shell settings get global "$k" | tr -d '\r')"
  done
} 2>&1 | tee "$OUT"

echo
echo "Saved to $OUT"
