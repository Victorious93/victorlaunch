# Inactivity wipe for the Island work profile

Owner's ask (23 Dec 2026): if the phone isn't unlocked within a set time, erase it, and keep counting even if the
phone dies and comes back on. Decisions so far:

- **What is erased:** the Island work profile only, the one VictorLaunch creates and owns (owner's pick, 24 Dec 2026).
  The personal side of the phone and VictorLaunch itself are left alone. A whole-phone wipe is a later, separate
  phase in droidcommand-AI's `docs/DEVICE_WIPE_PLAN.md` and needs the owner's own OK.
- **Who does what (owner agreed, 24 Dec 2026):** DroidCommand AI is the control panel: it holds the settings, the
  timer length, remote wipe and the logs. VictorLaunch counts down and runs the erase, because only the app that owns
  a work profile can erase it without root or Shizuku.
- **Default:** off. Timer 72 hours, settable from 2 to 720 hours. Warnings 24 hours and 1 hour before the wipe.

## Facts this rests on

| Fact | Confidence | Source |
|---|---|---|
| `DevicePolicyManager.wipeData` called by the profile owner of a managed profile erases that profile and its data. | [Certain] | Android `DevicePolicyManager.wipeData` reference |
| Only the profile owner (or a device owner / organization-owned profile owner) can make that call. Island's profile is VictorLaunch's: `IslandAdminReceiver` is its admin. | [Certain] | same, and `island/IslandManager.kt` |
| A signature permission can only be held by apps signed with the same key. DroidCommand AI and VictorLaunch use different keys (`keystore/README.md`, droidcommand-AI `docs/SIGNING.md`), so a signature permission can't let DroidCommand in. VictorLaunch's rule is to authorize exported components by package plus pinned signing certificate (`security/SigningCerts.kt`), and the bridge already does that for DroidCommand. | [Certain] | `CLAUDE.md`, Android permission docs |
| After a reboot the work profile stays encrypted until the screen lock is entered, so nothing in it, this timer included, runs before that. | [Likely] | Android Direct Boot guide |
| A paused (quiet mode) work profile runs no apps, so the timer can't wipe while Island is paused. | [Likely] | Android quiet mode behaviour; not checked on a phone |
| Starting an activity from the background is blocked on Android 10+ except in listed cases; one is a launch "initiated by the device's launcher app". Whether that covers an alarm firing in the launcher is not stated. | [Likely] / unknown | Android "Restrictions on starting activities from the background" |

## How the countdown works (`core/island/InactivityWipe.kt`, built 24 Dec 2026)

- Each unlock is stored as wall-clock time, time since boot, and the boot count. Turning the feature on counts as an
  unlock, so the countdown always starts full.
- Within one boot, time since boot decides, so changing the phone's clock can't speed the wipe up or hold it off.
- After a reboot only the wall clock is left, so a deadline that passed while the phone was off wipes on the next
  check. A wall clock behind the last unlock counts as no time passed: a wrong clock can delay the wipe but never
  cause one.
- `decide()` returns Off, Wait (time left, a warning that is due, when to check again) or WipeNow.
- `parseSettings()` checks what DroidCommand sends: `enabled` (true or false) and `timeout_hours` (2 to 720).

Unit tests (`core/src/test/.../InactivityWipeTest.kt`) cover off by default, the exact deadline, clock changes during
one boot, a reboot mid-countdown, a deadline that passed while the phone was off, a clock set back across a reboot,
the 24 h and 1 h warnings, a short timer, and settings checks.

## Still to build (each its own PR, off by default)

1. **VictorLaunch wiring** (built 24 Dec 2026, `app/.../island/wipe/`, still unreachable until step 2): the
   personal-profile copy, which sees every unlock, keeps the state in its own preferences file (never backed up or
   exported), listens for `ACTION_USER_PRESENT` while VictorLaunch runs and for `BOOT_COMPLETED`, checks the deadline
   first on every unlock (a late unlock doesn't save the profile), schedules the next check with an inexact
   `AlarmManager` alarm (Doze can delay it by some minutes), shows the 24 h and 1 h warnings on the lock screen, and
   asks the work-profile copy to erase through the existing signed Island `wipe` command. A wipe that can't run yet
   is tried again every 15 minutes until the profile is gone, and then the feature turns itself off. Open questions
   for a phone test: whether the cross-profile `wipe` reaches the work-profile copy when the alarm fires in the
   background (see the last row of the facts table), and that a paused Island is erased once it is resumed.
   Robolectric tests (`app/src/test/.../InactivityWipeWiringTest.kt`) cover what is exported, the store, an unlock
   before and after the deadline, and an overdue check with no work profile.
2. **Settings from DroidCommand** (built 24 Dec 2026): bridge ops `island.wipe_timer.get` and `island.wipe_timer.set`
   (`docs/external-node.md`), answered only for DroidCommand's pinned package and signing certificate and for
   VictorLaunch's own UI. Every change, turning it off included, waits for Allow on the phone. Turning it on needs an
   Island work profile and a screen lock. `core/src/test/.../BridgeIslandWipeTimerTest.kt` covers another paired app
   being refused with external control on, a request that claims to be DroidCommand without the verified
   certificate being refused, the Allow and Deny paths, bad settings refused before any prompt, and dry run.
3. **droidcommand-AI:** the settings screen and the logs (built 24 Dec 2026, droidcommand-AI #556). Correction, same
   day: as merged, the two apps couldn't talk. DroidCommand's plain bridge frame had no nonce and named VictorLaunch
   `victorlaunch`, which VictorLaunch refused, and VictorLaunch's replies had no `node_id`, which DroidCommand refuses.
   Fixed in VictorLaunch (`ControllerWire`, `docs/external-node.md`); not yet tried on a phone.
4. **Remote wipe** (VictorLaunch side built 24 Dec 2026; the owner picked the VictorLinux coordinator as the channel):
   bridge ops `island.remote_wipe.set` and `island.wipe` (`docs/external-node.md`), both for DroidCommand's pinned
   package and certificate and VictorLaunch's own UI only. The remote wipe is off until DroidCommand turns it on and
   the owner taps **Allow** on the phone; turning it on needs an Island work profile and a screen lock. While it is on,
   `island.wipe` erases Island without asking, because a lost phone can't answer: the request must say
   `destructive: true` and carry a `wipe_id`. Checking that the wipe really came from the owner's coordinator
   (its signature, its age, whether this phone was named) is DroidCommand's job, before it calls `island.wipe`.
   A wipe once accepted runs to the end through the same 15-minute retry as the inactivity wipe, whatever the
   inactivity wipe's own settings; another request meanwhile starts nothing new. When Island is gone, both the
   inactivity wipe and the remote wipe turn themselves off, so a new Island inherits neither, and a lock-screen
   notification says a remote wipe erased it. `core/src/test/.../BridgeIslandRemoteWipeTest.kt` covers another app
   and a forged controller refused, Allow and Deny on the switch, the wipe refused while off and run without a
   prompt once on, `destructive` and bad params refused, and dry run; `InactivityWipeWiringTest` covers the store
   defaults, no work profile, a repeated request and both switches turning off. droidcommand-AI and the VictorLinux
   coordinator sides are separate PRs.

Nothing here has run on a phone.

## Rooted whole-phone wipe (built 24 Dec 2026, off by default, not tried on a phone)

Victorious said "Start it" to the whole-phone wipe for rooted phones. `phone.wipe.set` (`enabled`, optional `timer`)
turns it on from DroidCommand AI after Allow on the phone; turning it on needs Dev panel → Allow root and `su` giving
uid 0 (`id -u`), so a root manager asks the owner then. While it is on, `phone.wipe` (a remote wipe DroidCommand
checked, `destructive: true`) factory-resets the phone, and with `timer` on so does the inactivity deadline.

- The reset is Android's own `android.intent.action.FACTORY_RESET` broadcast to package `android`, sent as root
  (`core/island/PhoneWipe.kt`). [Likely, not tried on a phone] AOSP's `MasterClearReceiver` accepts it from uid 0;
  some makers' builds may not.
- Root failing (not allowed, `su` refused, command error) erases Island instead, which is less than the owner
  allowed. A reset that was asked but didn't happen is caught by the next check 15 minutes later, which erases Island.
- The timer path lives inside the Island inactivity wipe, so it needs an Island and a screen lock like the rest.
- Tests: `core/src/test/.../BridgePhoneWipeTest.kt` (controller only, Allow and Deny, refused while off, exact
  params, `destructive`, dry run, root check output).

