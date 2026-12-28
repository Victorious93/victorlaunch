#!/usr/bin/env bash
# Victorious Framework · runs every VictorLaunch device test on one emulator or phone
# (docs/DEVICE_TESTS.md). CI calls it from .github/workflows/android.yml.
#
#   1. Smoke tests (app/src/androidTest, UiAutomator, StrictMode + LeakCanary in the test process)
#   2. Overnight idle soak (idle-soak.sh): PIN lock, Doze, wake, unlock
#   3. Monkey stress run (monkey.sh), last, since random taps can change settings
#
# Every stage runs even if an earlier one failed; the script exits 1 if any failed.
#
# Usage: run-device-tests.sh <dir-with-apks> <artifacts-dir>
#   The APK dir must hold the app APK and the androidTest APK (any sub-folder).
# Env: SOAK_MINUTES (20), MONKEY_EVENTS (5000), WORK_PROFILE (1), SKIP_SMOKE/SKIP_SOAK/SKIP_MONKEY.
#
# Runs on an emulator only by default: it sets a lock PIN, makes a work profile and sends random
# input. Set ALLOW_REAL_DEVICE=1 to run it on a phone you are happy to have changed.
set -uo pipefail

APKS=${1:?usage: run-device-tests.sh <dir-with-apks> <artifacts-dir>}
OUT=${2:?usage: run-device-tests.sh <dir-with-apks> <artifacts-dir>}
SOAK_MINUTES=${SOAK_MINUTES:-20}
MONKEY_EVENTS=${MONKEY_EVENTS:-5000}
PKG=com.victorious.launch
TEST_PKG=$PKG.test
RUNNER=$TEST_PKG/com.victorious.launch.test.VictorLaunchTestRunner
HERE=$(cd "$(dirname "$0")" && pwd)
mkdir -p "$OUT"
OUT=$(cd "$OUT" && pwd)
SUMMARY="$OUT/summary.md"
RESULT=0
log() { echo "[device-tests $(date -u +%H:%M:%S)] $*"; }

adb wait-for-device
if [ "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" != "1" ] && [ "${ALLOW_REAL_DEVICE:-0}" != "1" ]; then
  echo "This is not an emulator. It sets a lock PIN, makes a work profile and sends random input."
  echo "Set ALLOW_REAL_DEVICE=1 to run it anyway."
  exit 2
fi
for _ in $(seq 1 120); do
  [ "$(adb shell getprop sys.boot_completed | tr -d '\r')" = "1" ] && break
  sleep 2
done
adb root >/dev/null 2>&1 && adb wait-for-device
sleep 2
adb logcat -G 16M >/dev/null 2>&1 || true
adb logcat -b all -v threadtime > "$OUT/logcat-full.txt" 2>&1 &
LOGCAT_PID=$!
trap 'kill $LOGCAT_PID 2>/dev/null' EXIT

APP_APK=$(find "$APKS" -name '*.apk' ! -name '*androidTest*' | head -n1)
TEST_APK=$(find "$APKS" -name '*androidTest*.apk' | head -n1)
log "app: ${APP_APK:-missing}; tests: ${TEST_APK:-missing}"
adb shell getprop ro.build.fingerprint > "$OUT/device.txt"
adb shell wm size >> "$OUT/device.txt"

{
  echo "## VictorLaunch device tests"
  echo
  echo "Emulator: \`$(head -n1 "$OUT/device.txt" | tr -d '\r')\`"
  echo
} > "$SUMMARY"

if [ -z "$APP_APK" ]; then
  echo "**No app APK found.**" >> "$SUMMARY"
  exit 1
fi
adb install -r -t "$APP_APK" > "$OUT/install.txt" 2>&1 || { cat "$OUT/install.txt"; echo "**Install failed.**" >> "$SUMMARY"; exit 1; }
[ -n "$TEST_APK" ] && adb install -r -t "$TEST_APK" >> "$OUT/install.txt" 2>&1
adb shell cmd package set-home-activity "$PKG/.launcher.HomeActivity"
adb shell input keyevent KEYCODE_HOME
sleep 3
echo "Focus with the image's own launcher still on: $(adb shell dumpsys window | tr -d '\r' | grep -m2 -E 'mCurrentFocus|mFocusedApp' | tr -s ' ' | tr '\n' ' ')" | tee -a "$OUT/device.txt"
# The emulator image ships Pixel Launcher, which keeps a focused window behind VictorLaunch after
# it is made Home (seen in the first runs: VictorLaunch resumed, Pixel Launcher focused). That
# makes the focus checks meaningless, so take it out and use three-button navigation, which does
# not need it for Recents.
for l in com.google.android.apps.nexuslauncher com.android.launcher3; do
  adb shell pm disable-user --user 0 "$l" >/dev/null 2>&1
done
adb shell cmd overlay enable com.android.internal.systemui.navbar.threebutton >/dev/null 2>&1
# On a freshly booted image the Home choice sometimes doesn't take on the first try and Pixel
# Launcher keeps focus, which fails every test. Set Home through the role too, and try again
# until VictorLaunch's Home screen has focus (about 30 s at most).
focused_app() { adb shell dumpsys window | tr -d '\r' | grep -m1 -E 'mFocusedApp' ; }
# grep -c, not grep -q: with pipefail, grep -q exits at the first match and dumpsys can die of a
# broken pipe, so the pipeline failed even when VictorLaunch was Home.
home_is_victorlaunch() { focused_app | grep -c "$PKG/.launcher.HomeActivity" >/dev/null; }
for try in 1 2 3 4 5 6 7 8; do
  adb shell input keyevent KEYCODE_HOME
  sleep 3
  if home_is_victorlaunch; then break; fi
  log "Home is not VictorLaunch yet (try $try): $(focused_app | tr -s ' ')"
  adb shell cmd role add-role-holder android.app.role.HOME "$PKG" 0 >/dev/null 2>&1
  adb shell cmd package set-home-activity "$PKG/.launcher.HomeActivity" >/dev/null 2>&1
  for l in com.google.android.apps.nexuslauncher com.android.launcher3; do
    adb shell am force-stop "$l" >/dev/null 2>&1
    adb shell pm disable-user --user 0 "$l" >/dev/null 2>&1
  done
  sleep 2
  # Still Pixel Launcher after a few tries: disable it outright (it may have been re-enabled or
  # never disabled) and start VictorLaunch's Home screen directly.
  if [ "$try" -ge 3 ]; then
    for l in com.google.android.apps.nexuslauncher com.android.launcher3; do
      adb shell pm disable-user --user 0 "$l" 2>&1 | tr -d '\r' | sed "s/^/  disable $l: /"
    done
    adb shell am start -W -a android.intent.action.MAIN -c android.intent.category.HOME >/dev/null 2>&1
  fi
done
if ! home_is_victorlaunch; then
  log "VictorLaunch is still not Home after setup: $(focused_app | tr -s ' ')"
  adb shell cmd package resolve-activity -c android.intent.category.HOME -a android.intent.action.MAIN 2>&1 | tr -d '\r' | head -n 5
fi
echo "Focus after: $(adb shell dumpsys window | tr -d '\r' | grep -m2 -E 'mCurrentFocus|mFocusedApp' | tr -s ' ' | tr '\n' ' ')" | tee -a "$OUT/device.txt"

# A work profile VictorLaunch did not make, like one made by the Island app.
if [ "${WORK_PROFILE:-1}" = "1" ]; then
  MADE=$(adb shell pm create-user --profileOf 0 --managed VLTestWork 2>&1 | tr -d '\r')
  WORK=$(echo "$MADE" | grep -oE 'id [0-9]+' | grep -oE '[0-9]+')
  if [ -n "$WORK" ]; then
    adb shell am start-user -w "$WORK" >/dev/null 2>&1
    for p in com.android.settings com.android.contacts com.google.android.contacts com.android.deskclock com.google.android.deskclock com.android.chrome; do
      adb shell pm install-existing --user "$WORK" "$p" >/dev/null 2>&1
    done
    log "work profile user $WORK"
    echo "Work profile: user $WORK (made by the test, not by VictorLaunch)." >> "$SUMMARY"
  else
    log "could not make a work profile; the Island launch test will skip. pm said: $(echo "$MADE" | head -c 300)"
    log "users now: $(adb shell pm list users 2>&1 | tr -d '\r' | tr '\n' ' ')"
    echo "Work profile: could not be made, the Island launch test skipped." >> "$SUMMARY"
  fi
  echo >> "$SUMMARY"
fi

# ---------------------------------------------------------------- 1. smoke tests
if [ "${SKIP_SMOKE:-0}" != "1" ]; then
  if [ -n "$TEST_APK" ]; then
    log "smoke tests"
    adb shell rm -rf "/sdcard/Android/data/$PKG/files/test-artifacts" >/dev/null 2>&1
    # A hung test (an ANR, a wait that never ends) must not eat the whole job.
    timeout "${SMOKE_TIMEOUT:-1500}" adb shell am instrument -w -r "$RUNNER" > "$OUT/instrument.txt" 2>&1
    if [ $? -eq 124 ]; then
      echo "INSTRUMENTATION_FAILED: timed out after ${SMOKE_TIMEOUT:-1500}s" >> "$OUT/instrument.txt"
      adb shell am force-stop "$PKG"
    fi
    grep -E "INSTRUMENTATION_STATUS: test=|INSTRUMENTATION_STATUS_CODE: -?[0-9]" "$OUT/instrument.txt" | paste - - | sed 's/INSTRUMENTATION_STATUS: test=//; s/INSTRUMENTATION_STATUS_CODE: /code /' | head -n 60
    if ! python3 -I "$HERE/instrument_report.py" "$OUT/instrument.txt" "$OUT/smoke-summary.md"; then
      RESULT=1
      # Artifacts can be hard to open, so put the evidence in the job log too.
      echo "----- smoke test failures"
      cat "$OUT/smoke-summary.md"
      echo "----- end of instrument output"
      tail -n 40 "$OUT/instrument.txt"
      echo "----- VictorLaunch crashes in logcat so far"
      grep -A40 "FATAL EXCEPTION" "$OUT/logcat-full.txt" | grep -B2 -A38 "Process: $PKG" | head -n 120
      echo "-----"
    fi
    mkdir -p "$OUT/smoke"
    adb pull "/sdcard/Android/data/$PKG/files/test-artifacts/." "$OUT/smoke/" >/dev/null 2>&1 || true
    cat "$OUT/smoke-summary.md" >> "$SUMMARY"
    if [ -s "$OUT/smoke/strictmode-counts.txt" ]; then
      {
        echo
        echo "StrictMode (report only, top 15; full list in smoke/strictmode.txt):"
        echo '```'
        sort -t$'\t' -k1,1nr "$OUT/smoke/strictmode-counts.txt" | head -n 15
        echo '```'
        if grep -qE $'\tvm (LeakedRegistrationObjects|LeakedClosableObjects|IntentReceiverLeaked|ServiceConnectionLeaked)' "$OUT/smoke/strictmode-counts.txt"; then
          echo "**A receiver, service connection or closable leaked** (vm lines above). Leaks like this can build up while the phone sleeps."
        fi
      } >> "$SUMMARY"
    fi
    [ -s "$OUT/smoke/notes.txt" ] && { echo; echo "Notes:"; echo '```'; cat "$OUT/smoke/notes.txt"; echo '```'; } >> "$SUMMARY"
    echo >> "$SUMMARY"
  else
    echo "**No androidTest APK, smoke tests not run.**" >> "$SUMMARY"
    RESULT=1
  fi
fi

# ---------------------------------------------------------------- 2. idle soak
if [ "${SKIP_SOAK:-0}" != "1" ]; then
  log "idle soak, $SOAK_MINUTES min"
  # A fresh process, started the way the phone starts its Home app.
  adb shell am force-stop "$PKG"
  adb shell input keyevent KEYCODE_HOME
  sleep 4
  "$HERE/idle-soak.sh" "$OUT/soak" "$SOAK_MINUTES" || RESULT=1
  cat "$OUT/soak/soak-summary.md" >> "$SUMMARY" 2>/dev/null || echo "**Soak did not write a summary.**" >> "$SUMMARY"
  echo >> "$SUMMARY"
fi

# ---------------------------------------------------------------- 3. monkey
if [ "${SKIP_MONKEY:-0}" != "1" ]; then
  log "monkey, $MONKEY_EVENTS events"
  "$HERE/monkey.sh" "$OUT/monkey" "$MONKEY_EVENTS" || RESULT=1
  cat "$OUT/monkey/monkey-summary.md" >> "$SUMMARY" 2>/dev/null
  echo >> "$SUMMARY"
fi

# ---------------------------------------------------------------- crashes the system kept
adb shell dumpsys dropbox --print data_app_crash > "$OUT/dropbox-crashes.txt" 2>/dev/null
adb shell dumpsys dropbox --print data_app_anr > "$OUT/dropbox-anrs.txt" 2>/dev/null
adb shell dumpsys dropbox --print system_app_crash >> "$OUT/dropbox-crashes.txt" 2>/dev/null
crashes=$(grep -c "Process: $PKG" "$OUT/dropbox-crashes.txt" 2>/dev/null || true)
anrs=$(grep -c "Process: $PKG" "$OUT/dropbox-anrs.txt" 2>/dev/null || true)
{
  echo "### Crashes Android recorded for VictorLaunch over the whole run"
  echo
  echo "Crashes: ${crashes:-0}. ANRs: ${anrs:-0}. (dropbox-crashes.txt, dropbox-anrs.txt)"
} >> "$SUMMARY"
if [ "${crashes:-0}" -gt 0 ] || [ "${anrs:-0}" -gt 0 ]; then RESULT=1; fi

[ -n "${GITHUB_STEP_SUMMARY:-}" ] && cat "$SUMMARY" >> "$GITHUB_STEP_SUMMARY"
echo "===== summary"
cat "$SUMMARY"
log "done, result $RESULT"
exit $RESULT
