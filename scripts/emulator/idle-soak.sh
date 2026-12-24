#!/usr/bin/env bash
# Victorious Framework · VictorLaunch overnight idle soak (docs/DEVICE_TESTS.md)
#
# Recreates "set it as Home, use it a moment, lock the phone, sleep": sets a lock PIN, makes
# VictorLaunch the Home app, locks the screen, keeps the device in Doze (with short maintenance
# windows, like a real night) and samples VictorLaunch every minute. Then it wakes the phone and
# checks that the PIN pad draws, that the PIN unlocks, and that home shows.
#
# Fails when, during the idle time:
#   - the screen turned itself on,
#   - VictorLaunch crashed, hit an ANR or restarted,
#   - open service connections, binder references, threads, file handles or memory kept growing,
#   - the PIN pad was missing or blank on wake, or home did not show after unlocking.
#
# Usage: idle-soak.sh <artifacts-dir> [minutes]
# Needs: adb with one device (root makes the fd and binder counts available).
set -uo pipefail

OUT=${1:?usage: idle-soak.sh <artifacts-dir> [minutes]}
MINUTES=${2:-20}
PKG=com.victorious.launch
HOME_CMP="$PKG/.launcher.HomeActivity"
PIN=${SOAK_PIN:-1234}
SAMPLE_SECONDS=${SOAK_SAMPLE_SECONDS:-60}
IDLE_MINUTES=${SOAK_IDLE_MINUTES:-4}
WINDOW_SECONDS=${SOAK_WINDOW_SECONDS:-60}
SETTLE_SAMPLES=${SOAK_SETTLE_SAMPLES:-2}
# Allowed growth from the first settled sample to the last one.
MAX_CONN_GROWTH=${SOAK_MAX_CONN_GROWTH:-3}
MAX_BINDER_GROWTH=${SOAK_MAX_BINDER_GROWTH:-25}
MAX_FD_GROWTH=${SOAK_MAX_FD_GROWTH:-40}
MAX_THREAD_GROWTH=${SOAK_MAX_THREAD_GROWTH:-20}
MAX_PSS_GROWTH_KB=${SOAK_MAX_PSS_GROWTH_KB:-40960}
HERE=$(cd "$(dirname "$0")" && pwd)

mkdir -p "$OUT"
CSV="$OUT/soak-samples.csv"
SUMMARY="$OUT/soak-summary.md"
FAILS=()
WARNS=()

ash() { adb shell "$@" 2>/dev/null | tr -d '\r'; }
log() { echo "[soak $(date -u +%H:%M:%S)] $*"; }
fail() { FAILS+=("$*"); log "FAIL: $*"; }
warn() { WARNS+=("$*"); log "warn: $*"; }

pid_of() { ash pidof "$PKG" | awk '{print $1}'; }

binder_file() {
  local pid=$1
  for f in "/dev/binderfs/binder_logs/proc/$pid" "/sys/kernel/debug/binder/proc/$pid"; do
    if [ -n "$(ash "test -r $f && echo y")" ]; then echo "$f"; return; fi
  done
}

# One CSV row: time, minute, wakefulness, screen, pid, pss_kb, threads, fds, binder_refs,
# binder_nodes, conn_bindings, conn_records, alarms, jobs, wakelocks
sample() {
  local minute=$1 pid pss threads fds refs nodes conns crecs alarms jobs wl wake screen bf uid
  pid=$(pid_of)
  wake=$(ash dumpsys power | grep -m1 -o 'mWakefulness=[A-Za-z]*' | cut -d= -f2)
  screen=$(ash dumpsys display | grep -m1 -o 'mScreenState=[A-Z_]*' | cut -d= -f2)
  pss=-1 threads=-1 fds=-1 refs=-1 nodes=-1 conns=-1 crecs=-1
  if [ -n "$pid" ]; then
    pss=$(ash dumpsys meminfo "$PKG" | awk '/TOTAL PSS:/{print $3; exit} /^ +TOTAL +[0-9]/{print $2; exit}')
    threads=$(ash cat "/proc/$pid/status" | awk '/^Threads:/{print $2}')
    fds=$(ash "ls /proc/$pid/fd 2>/dev/null | wc -l")
    bf=$(binder_file "$pid")
    if [ -n "$bf" ]; then
      refs=$(ash "grep -c '^  ref ' $bf")
      nodes=$(ash "grep -c '^  node ' $bf")
    fi
    # Bindings VictorLaunch's process holds to services (its own or other apps').
    conns=$(ash dumpsys activity services | grep -c "AppBindRecord.*$PKG")
    crecs=$(ash dumpsys activity processes "$PKG" | grep -c "ConnectionRecord")
  fi
  uid=$(ash dumpsys package "$PKG" | grep -m1 -o 'userId=[0-9]*' | cut -d= -f2)
  alarms=$(ash dumpsys alarm | grep -cE "^ +(RTC|ELAPSED)[A-Z_]* #[0-9]+: Alarm\{.*$PKG")
  jobs=$(ash dumpsys jobscheduler | grep -cE "JOB #u[0-9a-z]+/[0-9]+: [0-9a-f]+ $PKG/")
  wl=$(ash dumpsys power | sed -n '/^Wake Locks:/,/^$/p' | grep -cE "uid=${uid:-x}|WorkSource\{${uid:-x}")
  echo "$(date -u +%FT%TZ),$minute,${wake:-?},${screen:-?},${pid:-none},${pss:--1},${threads:--1},${fds:--1},${refs:--1},${nodes:--1},${conns:--1},${crecs:--1},$alarms,$jobs,$wl" >> "$CSV"
}

dumps() {
  local tag=$1
  ash dumpsys meminfo "$PKG" > "$OUT/soak-$tag-meminfo.txt"
  ash dumpsys activity processes "$PKG" > "$OUT/soak-$tag-activity-processes.txt"
  ash dumpsys activity services > "$OUT/soak-$tag-activity-services.txt"
  ash dumpsys activity activities > "$OUT/soak-$tag-activity-activities.txt"
  ash dumpsys power > "$OUT/soak-$tag-power.txt"
  ash dumpsys alarm > "$OUT/soak-$tag-alarm.txt"
  ash dumpsys jobscheduler > "$OUT/soak-$tag-jobscheduler.txt"
  ash dumpsys deviceidle > "$OUT/soak-$tag-deviceidle.txt"
  ash dumpsys window > "$OUT/soak-$tag-window.txt"
  local pid; pid=$(pid_of)
  if [ -n "$pid" ]; then
    local bf; bf=$(binder_file "$pid")
    [ -n "$bf" ] && ash cat "$bf" > "$OUT/soak-$tag-binder.txt"
    ash "ls -l /proc/$pid/fd" > "$OUT/soak-$tag-fds.txt"
  fi
}

shot() {
  local name=$1
  adb exec-out screencap -p > "$OUT/$name.png" 2>/dev/null
  adb exec-out screencap > "$OUT/$name.raw" 2>/dev/null
  local verdict rc
  verdict=$(python3 -I "$HERE/screen_stats.py" "$OUT/$name.raw"); rc=$?
  rm -f "$OUT/$name.raw"
  echo "$name: $verdict" >> "$OUT/soak-screens.txt"
  return $rc
}

focus() { ash dumpsys window | grep -m1 'mCurrentFocus' ; }

# ---------------------------------------------------------------- set up
log "setting up: PIN lock, VictorLaunch as Home, battery unplugged, $MINUTES min soak"
echo "time,minute,wakefulness,screen,pid,pss_kb,threads,fds,binder_refs,binder_nodes,conn_bindings,conn_records,alarms,jobs,wakelocks" > "$CSV"
adb shell locksettings clear --old "$PIN" >/dev/null 2>&1 || true
adb shell locksettings set-pin "$PIN" >/dev/null || fail "could not set a lock PIN"
adb shell cmd package set-home-activity "$HOME_CMP" >/dev/null
adb shell settings put system screen_off_timeout 30000
adb shell settings put global stay_on_while_plugged_in 0
adb shell svc power stayon false >/dev/null 2>&1 || true
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard >/dev/null 2>&1 || true
adb shell input keyevent KEYCODE_HOME
sleep 5
# A little use, as a person would: open the drawer and come back.
adb shell input keyevent KEYCODE_HOME
sleep 3
case "$(focus)" in *"$PKG"*) ;; *) warn "VictorLaunch did not have focus before locking: $(focus)";; esac
shot soak-before-lock || warn "home looked blank before locking"
START_PID=$(pid_of)
dumps start
adb logcat -c -b all >/dev/null 2>&1 || true

adb shell dumpsys battery unplug
adb shell input keyevent KEYCODE_SLEEP
sleep 5
log "locked; pid=$START_PID"

# ---------------------------------------------------------------- idle
END=$(( $(date +%s) + MINUTES * 60 ))
minute=0
cycle_start=$(date +%s)
adb shell dumpsys deviceidle force-idle deep >/dev/null
in_window=0
while [ "$(date +%s)" -lt "$END" ]; do
  sample "$minute"
  now=$(date +%s)
  if [ $in_window -eq 0 ] && [ $(( now - cycle_start )) -ge $(( IDLE_MINUTES * 60 )) ]; then
    # Maintenance window: Doze lets jobs and alarms run for a short while, as it does overnight.
    adb shell dumpsys deviceidle unforce >/dev/null
    in_window=1; cycle_start=$now
  elif [ $in_window -eq 1 ] && [ $(( now - cycle_start )) -ge "$WINDOW_SECONDS" ]; then
    adb shell dumpsys deviceidle force-idle deep >/dev/null
    in_window=0; cycle_start=$now
  fi
  sleep "$SAMPLE_SECONDS"
  minute=$(( minute + SAMPLE_SECONDS / 60 ))
done
sample "$minute"
adb logcat -d -b all -v threadtime > "$OUT/soak-logcat-idle.txt" 2>/dev/null
dumps end
log "idle done"

# ---------------------------------------------------------------- wake and unlock
keyguard_state() {
  {
    echo "--- $1"
    ash dumpsys window | grep -m1 'mCurrentFocus'
    ash dumpsys window policy | grep -iE 'keyguard|showing|occluded' | head -n 12
    ash dumpsys power | grep -m1 -o 'mWakefulness=[A-Za-z]*'
    ash dumpsys activity activities | grep -m3 -E 'ResumedActivity|topResumedActivity'
  } >> "$OUT/soak-keyguard.txt"
}
adb shell dumpsys deviceidle unforce >/dev/null
adb shell dumpsys battery reset >/dev/null
# Long enough that the screen does not time out while the checks below run.
adb shell settings put system screen_off_timeout 600000
adb shell input keyevent KEYCODE_WAKEUP
sleep 3
keyguard_state "after wake"
shot soak-wake-lockscreen || fail "the lock screen was blank on wake"
adb shell wm dismiss-keyguard >/dev/null 2>&1 || true
sleep 2
adb shell uiautomator dump /sdcard/soak-bouncer.xml >/dev/null 2>&1
adb pull /sdcard/soak-bouncer.xml "$OUT/soak-bouncer.xml" >/dev/null 2>&1
if ! grep -qE 'com.android.systemui:id/(key1|pinEntry|key_enter)' "$OUT/soak-bouncer.xml" 2>/dev/null; then
  # Some builds need a swipe up to bring the PIN pad.
  read -r W H < <(ash wm size | grep -oE '[0-9]+x[0-9]+' | tail -n1 | tr x ' ')
  adb shell input swipe $(( ${W:-1080} / 2 )) $(( ${H:-2400} * 4 / 5 )) $(( ${W:-1080} / 2 )) $(( ${H:-2400} / 5 )) 300
  sleep 2
  adb shell uiautomator dump /sdcard/soak-bouncer.xml >/dev/null 2>&1
  adb pull /sdcard/soak-bouncer.xml "$OUT/soak-bouncer.xml" >/dev/null 2>&1
fi
if grep -qE 'com.android.systemui:id/(key1|pinEntry|key_enter)' "$OUT/soak-bouncer.xml" 2>/dev/null; then
  log "PIN pad is on screen"
else
  fail "the PIN pad did not show after waking (see soak-pin-pad.png, soak-bouncer.xml)"
fi
keyguard_state "PIN pad"
shot soak-pin-pad || fail "the PIN pad screen was blank"
# Type the PIN one key at a time, the way a finger does, then Enter.
for digit in $(echo "$PIN" | grep -o .); do
  adb shell input keyevent "KEYCODE_$digit"
done
adb shell input keyevent KEYCODE_ENTER
sleep 4
keyguard_state "after PIN"
unlocked=0
for _ in 1 2 3; do
  case "$(focus)" in *"$PKG"*) unlocked=1; break ;; esac
  adb shell input keyevent KEYCODE_HOME
  sleep 3
done
if [ $unlocked -eq 1 ]; then
  log "home shows after unlock"
else
  keyguard_state "home missing"
  adb shell uiautomator dump /sdcard/soak-after-pin.xml >/dev/null 2>&1
  adb pull /sdcard/soak-after-pin.xml "$OUT/soak-after-pin.xml" >/dev/null 2>&1
  fail "home did not show after unlocking; focus: $(focus)"
fi
shot soak-home-after-unlock || fail "the screen was blank after unlocking"
echo "----- keyguard and focus during wake"; cat "$OUT/soak-keyguard.txt"
echo "----- screens"; cat "$OUT/soak-screens.txt"
adb shell locksettings clear --old "$PIN" >/dev/null 2>&1 || true
adb shell locksettings set-pin "$PIN" >/dev/null || fail "could not set a lock PIN"
adb shell cmd package set-home-activity "$HOME_CMP" >/dev/null
adb shell settings put system screen_off_timeout 30000
adb shell settings put global stay_on_while_plugged_in 0
adb shell svc power stayon false >/dev/null 2>&1 || true
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard >/dev/null 2>&1 || true
adb shell input keyevent KEYCODE_HOME
sleep 5
# A little use, as a person would: open the drawer and come back.
adb shell input keyevent KEYCODE_HOME
sleep 3
case "$(focus)" in *"$PKG"*) ;; *) warn "VictorLaunch did not have focus before locking: $(focus)";; esac
shot soak-before-lock || warn "home looked blank before locking"
START_PID=$(pid_of)
dumps start
adb logcat -c -b all >/dev/null 2>&1 || true

adb shell dumpsys battery unplug
adb shell input keyevent KEYCODE_SLEEP
sleep 5
log "locked; pid=$START_PID"

# ---------------------------------------------------------------- idle
END=$(( $(date +%s) + MINUTES * 60 ))
minute=0
cycle_start=$(date +%s)
adb shell dumpsys deviceidle force-idle deep >/dev/null
in_window=0
while [ "$(date +%s)" -lt "$END" ]; do
  sample "$minute"
  now=$(date +%s)
  if [ $in_window -eq 0 ] && [ $(( now - cycle_start )) -ge $(( IDLE_MINUTES * 60 )) ]; then
    # Maintenance window: Doze lets jobs and alarms run for a short while, as it does overnight.
    adb shell dumpsys deviceidle unforce >/dev/null
    in_window=1; cycle_start=$now
  elif [ $in_window -eq 1 ] && [ $(( now - cycle_start )) -ge "$WINDOW_SECONDS" ]; then
    adb shell dumpsys deviceidle force-idle deep >/dev/null
    in_window=0; cycle_start=$now
  fi
  sleep "$SAMPLE_SECONDS"
  minute=$(( minute + SAMPLE_SECONDS / 60 ))
done
sample "$minute"
adb logcat -d -b all -v threadtime > "$OUT/soak-logcat-idle.txt" 2>/dev/null
dumps end
log "idle done"

# ---------------------------------------------------------------- wake and unlock
adb shell dumpsys deviceidle unforce >/dev/null
adb shell dumpsys battery reset >/dev/null
adb shell input keyevent KEYCODE_WAKEUP
sleep 3
shot soak-wake-lockscreen || fail "the lock screen was blank on wake"
adb shell wm dismiss-keyguard >/dev/null 2>&1 || true
sleep 2
adb shell uiautomator dump /sdcard/soak-bouncer.xml >/dev/null 2>&1
adb pull /sdcard/soak-bouncer.xml "$OUT/soak-bouncer.xml" >/dev/null 2>&1
if ! grep -qE 'com.android.systemui:id/(key1|pinEntry|key_enter)' "$OUT/soak-bouncer.xml" 2>/dev/null; then
  # Some builds need a swipe up to bring the PIN pad.
  read -r W H < <(ash wm size | grep -oE '[0-9]+x[0-9]+' | tail -n1 | tr x ' ')
  adb shell input swipe $(( ${W:-1080} / 2 )) $(( ${H:-2400} * 4 / 5 )) $(( ${W:-1080} / 2 )) $(( ${H:-2400} / 5 )) 300
  sleep 2
  adb shell uiautomator dump /sdcard/soak-bouncer.xml >/dev/null 2>&1
  adb pull /sdcard/soak-bouncer.xml "$OUT/soak-bouncer.xml" >/dev/null 2>&1
fi
if grep -qE 'com.android.systemui:id/(key1|pinEntry|key_enter)' "$OUT/soak-bouncer.xml" 2>/dev/null; then
  log "PIN pad is on screen"
else
  fail "the PIN pad did not show after waking (see soak-pin-pad.png, soak-bouncer.xml)"
fi
shot soak-pin-pad || fail "the PIN pad screen was blank"
adb shell input text "$PIN"
adb shell input keyevent KEYCODE_ENTER
sleep 4
case "$(focus)" in
  *"$PKG"*) log "home shows after unlock" ;;
  *)
    adb shell input keyevent KEYCODE_HOME; sleep 3
    case "$(focus)" in
      *"$PKG"*) warn "home showed only after pressing Home: $(focus)" ;;
      *) fail "home did not show after unlocking; focus: $(focus)" ;;
    esac ;;
esac
shot soak-home-after-unlock || fail "home was blank after unlocking"
adb shell locksettings clear --old "$PIN" >/dev/null 2>&1 || warn "could not clear the lock PIN"
adb logcat -d -b all -v threadtime > "$OUT/soak-logcat-all.txt" 2>/dev/null

# ---------------------------------------------------------------- verdict
LOGC="$OUT/soak-logcat-idle.txt"
screen_ons=$(grep -cE 'screen_toggled: 1' "$LOGC" 2>/dev/null || true)
wakeups=$(grep -E 'PowerManagerService: Waking up from' "$LOGC" 2>/dev/null | grep -v 'WAKE_REASON_POWER_BUTTON' | wc -l)
[ "${screen_ons:-0}" -gt 0 ] && fail "the screen turned itself on $screen_ons time(s) while locked"
[ "${wakeups:-0}" -gt 0 ] && fail "something woke the device $wakeups time(s) while locked (see soak-logcat-idle.txt, 'Waking up from')"
if grep -A2 "FATAL EXCEPTION" "$LOGC" 2>/dev/null | grep -q "Process: $PKG"; then
  fail "VictorLaunch crashed while the phone slept (FATAL EXCEPTION in soak-logcat-idle.txt)"
fi
grep -q "ANR in $PKG" "$LOGC" && fail "VictorLaunch hit an ANR while the phone slept"

# Restarts and growth, from the first settled sample to the last.
python3 -I - "$CSV" "$SETTLE_SAMPLES" "$MAX_CONN_GROWTH" "$MAX_BINDER_GROWTH" "$MAX_FD_GROWTH" \
  "$MAX_THREAD_GROWTH" "$MAX_PSS_GROWTH_KB" "$START_PID" > "$OUT/soak-growth.txt" <<'PY'
import csv, sys
path, settle, mconn, mbind, mfd, mthr, mpss, start_pid = sys.argv[1:9]
rows = list(csv.DictReader(open(path)))
settle = int(settle)
lim = {"conn_bindings": int(mconn), "conn_records": int(mconn), "binder_refs": int(mbind),
       "binder_nodes": int(mbind), "fds": int(mfd), "threads": int(mthr), "pss_kb": int(mpss)}
pids = []
for r in rows:
    if r["pid"] not in ("none", "") and (not pids or pids[-1] != r["pid"]):
        pids.append(r["pid"])
if start_pid and pids and pids[0] != start_pid:
    pids.insert(0, start_pid)
print(f"pids seen: {' '.join(pids) or 'none'}")
if len(pids) > 1:
    print(f"FAIL VictorLaunch restarted {len(pids) - 1} time(s) while the phone slept")
if any(r["pid"] in ("none", "") for r in rows):
    print("WARN VictorLaunch was not running for part of the idle time")
awake = [r["minute"] for r in rows if r["wakefulness"] == "Awake"]
if awake:
    print(f"FAIL the device was awake at minute(s) {', '.join(awake)} while it should have slept")
# Compare within the last process only, so a restart is not read as growth.
last = [r for r in rows if r["pid"] == (pids[-1] if pids else None)]
base, end = (last[settle] if len(last) > settle else (last[0] if last else None)), (last[-1] if last else None)
if base and end:
    for key, limit in lim.items():
        a, b = int(base[key]), int(end[key])
        if a < 0 or b < 0:
            print(f"n/a {key}: not readable on this device")
            continue
        grew = b - a
        verdict = "FAIL" if grew > limit else "ok"
        print(f"{verdict} {key}: {a} -> {b} (+{grew}, limit +{limit}) from minute {base['minute']} to {end['minute']}")
PY
cat "$OUT/soak-growth.txt"
while IFS= read -r line; do
  case "$line" in FAIL*) fail "${line#FAIL }";; WARN*) warn "${line#WARN }";; esac
done < "$OUT/soak-growth.txt"

{
  echo "### Overnight idle soak ($MINUTES min locked with a PIN, Doze on)"
  echo
  if [ ${#FAILS[@]} -eq 0 ]; then echo "**Passed.**"; else echo "**Failed:**"; for f in "${FAILS[@]}"; do echo "- $f"; done; fi
  if [ ${#WARNS[@]} -gt 0 ]; then echo; echo "Warnings:"; for w in "${WARNS[@]}"; do echo "- $w"; done; fi
  echo
  echo '```'
  cat "$OUT/soak-growth.txt"
  cat "$OUT/soak-screens.txt" 2>/dev/null
  echo '```'
  echo "Samples: soak-samples.csv. Dumps at start and end: soak-start-*.txt, soak-end-*.txt."
} > "$SUMMARY"

[ ${#FAILS[@]} -eq 0 ]
