# VictorLaunch device tests (emulator)

Victorious Framework · written 2026-12-24.

Unit tests check logic. These tests run the real APK on an Android emulator, set as the Home
app, the way a phone runs it. They were added after VictorLaunch left a phone black overnight
with the lock screen PIN pad missing (Dec 24).

## What runs

| Stage | What it does | Fails when |
|---|---|---|
| Smoke tests (`app/src/androidTest`) | Sets VictorLaunch as Home and drives it through UiAutomator: home, Home presses, one Home press from an app opened from the drawer (personal and work) landing on home, drawer, drawer search, long-press menu, every Settings hub page scrolled to the end, Settings pages opened from low on the hub starting at their top, setup guide, Fleet page, Install / Update, widget picker (adds Device info), toolbar screens, rotation, screen off and on, and tapping an app in a work profile VictorLaunch did not make | a screen is missing or blank, one Home press after an app leaves the drawer open, a Settings page opens part-way down, VictorLaunch loses focus or restarts, the long-press menu ends under the navigation bar, a work app does not open, VictorLaunch crashes, or old home screens (Activities) are still alive after rotating 9 times |
| StrictMode (inside the smoke tests) | Logs disk and network use on the main thread, and leaked receivers, service connections, closables and Activities | report only: counts go in the job summary and `smoke/strictmode.txt` |
| Idle soak (`scripts/emulator/idle-soak.sh`) | Sets lock PIN 1234, makes VictorLaunch Home, locks the screen, unplugs the battery and keeps Doze on with a short maintenance window every few minutes, sampling VictorLaunch every minute. Then wakes, brings the PIN pad, types the PIN and checks home | the screen turns itself on, VictorLaunch crashes, hits an ANR or restarts, service connections, binder references, file handles, threads or memory keep growing, the PIN pad is missing or blank, or home does not show after unlock |
| Monkey (`scripts/emulator/monkey.sh`) | Random taps, swipes and keys on VictorLaunch only | VictorLaunch crashes or hits an ANR, or home is missing or blank afterwards |

Lengths: pull requests soak 15 min and send 4000 monkey events; pushes to `main` soak 30 min and
send 8000. A manual run (Actions → Android CI → Run workflow) takes any length, 60 min by default.

[Certain] The emulator is API 34 (Android 14), `google_apis`, x86_64, Pixel 6 size, with a
managed work profile made by the test script. The image's own Pixel Launcher is turned off and
three-button navigation is on, because Pixel Launcher kept a focused window behind VictorLaunch.
[Certain] StrictMode is only in the test APK and the test process: the debug APK people install is
unchanged. LeakCanary was tried and dropped: inside VictorLaunch's process it could not find its
own text resources and crashed.

## What the soak can and cannot see

[Certain] It samples, from VictorLaunch's own process: bindings it holds to services (`dumpsys
activity services`), connection records, binder references and nodes (binderfs logs, needs `adb
root`), open file handles, threads, PSS memory, its alarms, jobs and wake locks, and whether the
device was awake. The limits are at the top of `idle-soak.sh` and can be changed with `SOAK_*`
environment variables.

[Certain] The Dec 24 overnight glitch was traced to the DroidCommand status check binding every
15 seconds and never unbinding (fix in PR #206). [Likely] On the emulator DroidCommand is not
installed, so that exact path does not run there: `ControllerClient.pullSnapshots` returns
"controller missing" before it binds. [Likely] The soak would catch that leak as growing `conn_bindings` and `binder_refs` once a
DroidCommand build that accepts the bind is installed on the emulator; that needs an APK signed with
the pinned DroidCommand key, which this repo does not have.

[Guessing] A real phone runs more apps and vendor code than the emulator, so a pass here lowers the
risk of a repeat; it does not rule one out. The phone checks in `docs/TESTING.md` still matter.

## Where results go

The job summary (Actions run page) shows a table of smoke tests, the soak's growth numbers, the
monkey result and any crashes Android recorded. The artifact `victorlaunch-device-test-results` has
everything: screenshots, `instrument.txt`, `logcat-full.txt`, `soak/soak-samples.csv`, dumps of
memory, activity, power, alarms, jobs and Doze at the start and end of the soak, and the monkey log
with its seed.

## Gate

`debug-latest` is published by its own job, `Publish debug-latest`, which needs both the build and
`Device tests (emulator)`. If the device tests fail on `main`, `debug-latest` keeps the last build
that passed. [Certain] GitHub branch protection is not changed by this; making the job required
before merging a PR is a repository setting the owner turns on.

## Run it yourself

On a computer with the Android SDK and an emulator running (not a phone: the script sets a PIN,
makes a work profile and sends random input; it refuses a real device unless `ALLOW_REAL_DEVICE=1`):

```bash
./gradlew assembleDebug assembleDebugAndroidTest
SOAK_MINUTES=20 MONKEY_EVENTS=5000 \
  scripts/emulator/run-device-tests.sh app/build/outputs/apk build/device-test-results
```

Single stages: `SKIP_SMOKE=1`, `SKIP_SOAK=1`, `SKIP_MONKEY=1`. Repeat a monkey run with the seed
from its summary: `MONKEY_SEED=1234 scripts/emulator/monkey.sh out 5000`. The smoke tests alone run
from Android Studio or with `./gradlew connectedDebugAndroidTest`.

## On your phone, once the emulator run is clean

The emulator lowers the risk; your phone is the real check. Do this on a night when a dead phone
in the morning would not hurt you.

1. **Before you install:** turn on Developer options and USB debugging. On a computer with
   [Android platform-tools](https://developer.android.com/tools/releases/platform-tools), check
   `adb devices` lists the phone. This is your way out if the screen fails again.
2. **Install:** the `app-debug.apk` from the `debug-latest` pre-release (its title names the
   commit; it is published only after the emulator tests pass). Set VictorLaunch as Home.
3. **Use it for 5 minutes:** open the drawer, search, long-press an app, open Settings, add a
   widget, open an Island app if you have one. Then lock the phone and leave it on the table,
   not charging, for the night.
4. **In the morning:** press power. **Pass:** the lock screen and PIN pad show, the PIN unlocks,
   home shows. Then save the logs (below) even if it passed: they show whether anything grew.
5. **If it fails again:** do not type the PIN over and over. Plug in and run
   `adb uninstall com.victorious.launch` (removes VictorLaunch and gives the stock Home back; no
   safe mode needed). Then save the logs.

**Saving logs, one tap on the phone:** Settings → System → Developer options → **Take bug
report** → **Interactive report**. Android makes a zip and offers to share it when done.

**Saving logs, one command on a computer:** `scripts/phone-check/grab-logs.sh` (read-only). It
writes `victorlaunch-logs-<date>.zip` with logcat, crashes, ANRs, memory and the bindings
VictorLaunch holds, and prints the counts.

## Adding a test

Put UI tests in `app/src/androidTest/kotlin/com/victorious/launch/test/` and use `Device` for the
shared steps (`goHome`, `waitFor`, `assertHomeFocused`, `assertNotBlank`, `screenshot`). Find
controls by their visible text or content description, which is what a person sees.

---
Victorious Framework
