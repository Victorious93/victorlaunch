#!/usr/bin/env bash
# Victorious Framework · VictorLaunch monkey stress run (docs/DEVICE_TESTS.md)
#
# Sends random taps, swipes and keys to VictorLaunch only (other apps' screens are refused by
# the monkey), stops at the first crash or ANR, then checks home still shows and is drawn.
# Usage: monkey.sh <artifacts-dir> [events]   Env: MONKEY_SEED (default: random, printed)
set -uo pipefail
OUT=${1:?usage: monkey.sh <artifacts-dir> [events]}
EVENTS=${2:-5000}
SEED=${MONKEY_SEED:-$RANDOM}
PKG=com.victorious.launch
HERE=$(cd "$(dirname "$0")" && pwd)
mkdir -p "$OUT"
log() { echo "[monkey $(date -u +%H:%M:%S)] $*"; }

adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard >/dev/null 2>&1 || true
adb shell input keyevent KEYCODE_HOME
sleep 3
START_PID=$(adb shell pidof "$PKG" | tr -d '\r' | awk '{print $1}')
log "seed $SEED, $EVENTS events, pid $START_PID"
adb logcat -c -b all >/dev/null 2>&1 || true
timeout "${MONKEY_TIMEOUT:-1200}" adb shell monkey -p "$PKG" -s "$SEED" --throttle 120 \
  --pct-syskeys 0 --pct-appswitch 0 --pct-anyevent 0 \
  --monitor-native-crashes -v -v "$EVENTS" > "$OUT/monkey.txt" 2>&1
RC=$?
adb logcat -d -b all -v threadtime > "$OUT/monkey-logcat.txt" 2>/dev/null
FAILS=()
grep -q "// CRASH: $PKG" "$OUT/monkey.txt" && FAILS+=("VictorLaunch crashed (see monkey.txt, '// CRASH')")
grep -q "// NOT RESPONDING: $PKG" "$OUT/monkey.txt" && FAILS+=("VictorLaunch hit an ANR (see monkey.txt, '// NOT RESPONDING')")
grep -A2 "FATAL EXCEPTION" "$OUT/monkey-logcat.txt" | grep -q "Process: $PKG" && FAILS+=("FATAL EXCEPTION in VictorLaunch (monkey-logcat.txt)")
grep -q "ANR in $PKG" "$OUT/monkey-logcat.txt" && FAILS+=("ANR in VictorLaunch (monkey-logcat.txt)")
if [ $RC -ne 0 ] && [ ${#FAILS[@]} -eq 0 ]; then
  grep -q "Monkey finished" "$OUT/monkey.txt" || FAILS+=("monkey stopped early, exit $RC (see monkey.txt)")
fi
DONE=$(grep -oE 'Events injected: [0-9]+' "$OUT/monkey.txt" | tail -n1)

# Home must come back, drawn, after the run.
adb shell input keyevent KEYCODE_HOME
sleep 3
FOCUS=$(adb shell dumpsys window | tr -d '\r' | grep -m1 mCurrentFocus)
case "$FOCUS" in *"$PKG"*) ;; *) FAILS+=("home did not show after the monkey run; focus: $FOCUS");; esac
adb exec-out screencap -p > "$OUT/monkey-after.png" 2>/dev/null
adb exec-out screencap > "$OUT/monkey-after.raw" 2>/dev/null
SCREEN=$(python3 -I "$HERE/screen_stats.py" "$OUT/monkey-after.raw") || FAILS+=("home was blank after the monkey run")
rm -f "$OUT/monkey-after.raw"
END_PID=$(adb shell pidof "$PKG" | tr -d '\r' | awk '{print $1}')

{
  echo "### Monkey stress run ($EVENTS events, seed $SEED)"
  echo
  if [ ${#FAILS[@]} -eq 0 ]; then echo "**Passed.** ${DONE:-}"; else echo "**Failed:**"; for f in "${FAILS[@]}"; do echo "- $f"; done; fi
  echo
  echo "Process: $START_PID -> ${END_PID:-none}. Screen after: $SCREEN"
  echo "Re-run the same events with \`MONKEY_SEED=$SEED scripts/emulator/monkey.sh out $EVENTS\`."
  if grep -q "// CRASH\|// NOT RESPONDING" "$OUT/monkey.txt"; then
    echo; echo '```'; grep -A25 -m1 "// CRASH\|// NOT RESPONDING" "$OUT/monkey.txt"; echo '```'
  fi
} > "$OUT/monkey-summary.md"
cat "$OUT/monkey-summary.md"
[ ${#FAILS[@]} -eq 0 ]
