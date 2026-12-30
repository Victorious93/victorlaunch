# VictorLaunch phone test list

Victorious Framework · written 2026-12-23 from the code at `3f3bfe7` (PR #116); sections 6 to 8 added the same day at `d68d2bd` (PR #155); sections 9 and 10 and the new Settings paths at `d86730c` (PR #158).

Four things are merged and built but have not run on a phone yet: the fleet
installer, the Island command fix, the Hide and Lock switches, and the bridge
to DroidCommand AI (ROADMAP L2). This page is the order to try them in and what
a pass looks like. Results go in the table at the bottom.

[Certain] Every item below is in the `debug-latest` build: it is rebuilt from
`main` on every merge (PRs #67, #70, #73 and #94 to #97 are all older than
`3f3bfe7`). [Guessing] None of it has been seen working on a phone.

## Automated emulator tests (run before every build is published)

Since Dec 24 every pull request and every push to `main` also runs VictorLaunch on an Android
emulator: UI smoke tests, a locked overnight-style idle soak with a PIN, and a monkey stress run.
`debug-latest` is published only when they pass. What they cover, how to read the results and how
to run them yourself (`scripts/emulator/run-device-tests.sh`): [DEVICE_TESTS.md](DEVICE_TESTS.md).
They do not replace the phone checks below: an emulator is not your phone.

## Before you start

- **Phone:** one you control, with USB debugging on if you want the helper script.
- **VictorLaunch:** the `app-debug.apk` from the `debug-latest` pre-release
  (sign in to GitHub; the repo is private). If an older VictorLaunch signed with
  the revoked `1B:06:A8:…` key is on the phone, Android will refuse the update:
  uninstall that one first (this drops its home layout; export a backup first if
  you want it).
- **DroidCommand AI:** a debug build signed with `88:00:51:A6:…:C8:4D` (the
  fleet feed's v0.1.11 is). Needed for section 4 only.
- **Optional helper:** `scripts/phone-check/phone-check.sh` runs the adb parts of
  sections 2 and 4 in one go and saves a text report. It only reads; it installs
  and changes nothing.

## 1. Fleet installer (PRs #67, #75, #77)

1. Settings → **Fleet** → **Install / Update fleet apps** (or tap **Fleet apps**
   on the row above the dock → **Install / Update fleet apps**).
2. **Pass:** a summary card with pills (updates, installed, to get), then cards
   **Updates**, **Get**, **Installed** and **Can't install**. Each app is one
   row with its icon, a short version line and one **Install** or **Update**
   button, or a Current, Newer or Untrusted pill (#141).
3. Tap **Install** on a small app you don't have yet.
4. **Pass:** the first time, Android asks you to **Allow installs from
   VictorLaunch**; after that a progress bar runs, Android's own install
   sheet appears, and once you accept, the app moves to **Installed**.
5. If any app shows **Update available**, tap **Update**. **Pass:** same as
   step 4, and your data in that app is still there.
6. **Pass:** no app under **Can't install** or marked **Untrusted** offers an
   Install button. Install from a file is in each row's menu.

**Fail:** a crash, a row that installs without Android's sheet, or a refusal on
an app whose feed row was refreshed after its latest release.

[Likely] VictorLaunch's **own** row can say *Refused … the download's checksum
or signer doesn't match* for up to an hour after any VictorLaunch merge, because
`debug-latest` is rebuilt and the feed refreshes hourly (fleet-manifest PR #22).
That refusal is the safety check working, not a fail.

## 2. Island command fix (PRs #70, #71)

Skip if you don't use Island. Creating one makes a real work profile; Island
screen → **Remove work profile** takes it away again.

**Already have a work profile?** Most phones allow only one, so VictorLaunch
won't offer **Create work profile** and treats the one you have as its Island.
Section 2b of the helper script shows which app owns it. Read from the code at
`9de8e42`:

- **Made by another app** (Island, Insular, Shelter, a work account): the Island
  tab lists its apps and **Pause** / **Resume** work. [Likely] **Clone**,
  **Freeze**, **Offline** and **Wipe** don't reach it: VictorLaunch is not its
  owner, so its commands stop with no message. With Shizuku on, Clone, Freeze
  and Hide go through Shizuku instead, Offline only freezes apps, and Wipe still
  doesn't. VictorLaunch
  can't wipe a profile another app owns. Record which of these you see.
- **Made by an older VictorLaunch signed with the revoked `1B:06:A8:…` key:**
  [Likely] Android refuses the new build (a different signer for a package that
  is also installed in the work profile) until you remove that profile.
- **Made by a VictorLaunch with the current key:** installing the new build
  updates both copies.

[Likely] Even on VictorLaunch's own Island, the personal-side commands are
sent with the package name set, which Android doesn't forward across profiles.
If step 1 does nothing without Shizuku, that's this, not your phone: note it in
the table.

1. Island screen → **Clone** one personal app into Island, then **Freeze** it,
   then **Unfreeze** it.
2. **Pass:** each step works: the cloned app shows in the Island tab, it won't
   open while frozen, and it opens again after Unfreeze. This proves VictorLaunch
   can still send its own commands.
3. Run the helper script (or its section 3 by hand).
4. **Pass:** for the work-profile user it prints *Permission Denial* or
   *SecurityException* (or that the activity can't be resolved, when
   VictorLaunch isn't in that profile). That is the fix: an app without the VictorLaunch key
   can't start Island commands. The script sends no command, so nothing in Island
   changes even if this failed.
5. **Pass:** section 2 of the script prints `prot=signature`.

## 3. Hide and Lock (PRs #73, #94 to #97)

1. Settings → **Privacy & security** → **Locked and hidden apps**. Pick one
   test app; turn **Hide** on.
2. **Pass:** it's gone from the drawer and from search, and still opens from
   Android's own app settings.
3. Turn **Hide** off and **Lock** on for the same app.
4. **Pass:** tapping it in the drawer, from search, or from a home icon asks
   for your fingerprint or PIN first; cancel and it doesn't open.
5. **Pass:** while locked, its long-press menu and search show no app
   shortcuts or previews (#95).
6. Turn **Lock** off. **Pass:** Android asks for your fingerprint or PIN
   before the switch moves (#97).
7. Optional: long-press a home folder → **Lock folder**. **Pass:** opening it
   asks for your fingerprint or PIN (#96).

## 4. DroidCommand bridge (ROADMAP L2)

Both apps installed on the same phone.

1. Open VictorLaunch, wait 30 seconds.
2. **Pass:** Settings → **Fleet** → **Pair DroidCommand AI** lists the pinned debug controller
   and doesn't say *DroidCommand AI is not installed*, and the status tray rows
   show values (or **stale**), not *no data* everywhere. Empty Mesh / VPN / SMS rows are fine if those apps aren't
   installed; the tray never fills in fake rows.
3. In DroidCommand AI: **Tools** → **Approved commands** → VictorLaunch row →
   **Check status**.
4. **Pass:** the row says it's reachable and shows a check time. [Guessing] If
   it asks you to pair first, pair it from DroidCommand's Fleet screen and try
   again; note that in the table.
5. Run the helper script. **Pass:** section 4 shows `VictorLaunchAudit` lines
   with `ok=true` from DroidCommand's checks. [Guessing] Plain status reads may
   not be logged; if section 4 is empty but steps 2 and 4 passed, count it as a
   pass and note it.
6. Optional (#94): lock an app in Lockdown, then from DroidCommand **Send
   command** → `app.launch` for that app ([Guessing] if its menu offers it). **Pass:** VictorLaunch answers with a
   `permission` error and the app doesn't open without your fingerprint.

## 5. First-run setup guide

Needs a fresh install: uninstall VictorLaunch first (export a backup if you
want your layout), then install `debug-latest`.

1. Open VictorLaunch. **Pass:** the **Set up VictorLaunch** page shows before
   the home screen.
2. Tap **Start**, then on each step tap its button, set the thing in Android,
   and come back. **Pass:** the step turns to **✓ Done** without leaving the
   page, and the count at the top goes up.
3. On a step you don't want, tap **Skip this step**. **Pass:** it moves on and
   the summary lists it as **Skipped**.
4. Tap **Finish**, then press Home, rotate the phone and restart it.
   **Pass:** the guide doesn't open again.
5. Settings → **Setup & backup** → **Setup guide** → **Open setup guide**. **Pass:** it opens with
   the same marks.
6. If a work profile from another app is on the phone: **Pass:** the Island
   step says another app made it, instead of offering **Create work profile**.

## 6. Privacy: Lock app, Clone to Island, Guest mode (PRs #135, #145)

1. In the drawer, long-press an app → **Lock app (fingerprint or PIN)**. **Pass:** Android asks
   for your fingerprint or PIN first, and afterwards opening that app asks again.
2. Long-press it again → **Unlock app**. **Pass:** it asks first, then opens freely.
3. With Island set up: long-press an app → **Clone to Island**. **Pass:** the app shows up in the
   Island tab (Android may ask to confirm the install).
4. Settings → **Privacy & security** → **Guest mode**: pick two apps, turn it on. **Pass:** home shows only those two apps,
   with no drawer, dock, search or settings. Without a screen lock it refuses to start and says so.
5. Tap **Leave**. **Pass:** it asks for your fingerprint or PIN, then the normal home comes back.

## 7. Backups and DroidCommand actions (PRs #138, #150)

1. Settings → **Setup & backup** → **Backup** → **Restore an automatic backup…** the day after installing. **Pass:** at least one
   **Daily** copy is listed, and choosing it shows the same preview as a file import, changing
   nothing until you confirm.
2. Import any backup file. **Pass:** the list then also has a **Before an import** copy.
3. With both apps installed (section 4), send `fleet.actions.list` from DroidCommand, then
   `fleet.action.open` for one of the listed actions ([Guessing] if its menu offers custom ops).
   **Pass:** VictorLaunch shows an **Allow remote fleet.action.open?** prompt naming the action and
   app. **Deny** opens nothing; **Allow** opens it. A Mesh or router VPN switch is refused without
   any prompt.
4. **Zip backup** (Settings → **Backup** → **Back up everything to a zip…**). Pick Downloads.
   **Pass:** a `victorlaunch-backup-….zip` file appears there. Change the theme, move an icon and
   give a widget a new look, then **Restore from a zip…** and pick that file. **Pass:** a preview
   lists the layout, setting and widget changes under a warning, and nothing changes until you tap
   **Replace and restore**. After it: the theme, icon and widget look are back. Then tap **Undo the
   last zip restore…** and confirm. **Pass:** your changes from before the restore are back.

## 8. Home look and gestures (PRs #124 to #155)

One pass through Settings → **Home screen** (dock, icons and gestures); note anything that looks wrong.
1. **Hide the status bar on home** and **Dark status bar icons**. **Pass:** the bar hides (a swipe
   from the top shows it for a moment) and the icons turn dark.
2. **Wallpaper moves with the pages**. **Pass:** with a wide wallpaper, it slides as you swipe pages.
3. **App open animation**: try Zoom and None. **Pass:** apps open with that animation.
4. **Folder preview** Stack and Fan, **Folder background** Circle. **Pass:** home folders change,
   and the icons stay inside the folder.
5. Set Double-tap to **Page overview**. **Pass:** the page list opens; Add page, Move down, Make
   main and Delete (on the new empty page) all work, and Home then returns to the main page.
6. Set gestures to **Jump to a page** and **Open an app shortcut**. **Pass:** each goes to the page or
   opens the shortcut you picked; a locked app asks for your fingerprint or PIN first.
7. Set the Home button to **Recent apps**. **Pass:** pressing Home on the main page opens Recents
   (needs the "VictorLaunch gesture actions" accessibility service).

## 9. Redesign: look, Settings, drawer, Install, Mods, GitHub (PRs #133, #137, #139 to #142)

1. **Home look (#133).** **Pass:** text on the wallpaper is readable, the
   header is a row of short pills (tiles with no data are hidden), and the
   drawer, Settings and Install / Update are solid, with no home text showing
   through. The Fleet page shows cards, including **Get more fleet apps**.
2. **Settings hub (#139).** Open Settings. **Pass:** a search box and ten
   pages in four groups. Type `lock`: **Locked and hidden apps** shows. Back
   goes page → hub → closed. If VictorLaunch isn't your Home app, a card at the
   top offers to fix that.
   Open any page, such as **Look** or **Power tools**. **Pass:** it has the
   hub's look: back arrow, the page's coloured icon tile and a large title,
   then each part under a small caps label in its own rounded card, with
   radio buttons for choices and setting names in the main text colour. The
   last card clears the navigation bar. **Home gestures**, **Dock & icons**
   and **Theme gallery** open with the same header.
   Open **Add-ons**. **Pass:** ten add-ons, each with an icon, a summary and a
   switch (Network Monitor, Recent apps and Root modules have **Open** instead;
   Recent apps opens Home gestures and Root modules opens Mods). Switch **Router VPN** off:
   the VPN tile leaves the Fleet page and its widget leaves the widget list;
   switch it back on and both return. With Pyra Claw installed, **Pyra Claw
   dashboard** → **Add widget** places Pyra Claw's widget on home.
   With DroidCommand AI installed, **DroidCommand assistant** → **Add widget**.
   **Pass:** Chat, Toolbox, Notes and Auto each open that DroidCommand screen;
   **Ask** shows the Ask box over home, and DroidCommand asks you to allow the
   question before it answers. Uninstall DroidCommand (or switch the add-on
   off) and tap a button. **Pass:** nothing opens in DroidCommand; a note says
   why and fleet Install / Update opens.
3. **Drawer categories (#137).** **Pass:** the Fleet chip holds only fleet
   apps, and chips such as AI, Dev & Security and Shopping hold the apps you'd
   expect. Long-press an app → **Categories…** → pick one under **Sorted into**. **Pass:** it
   moves at once; **Automatic** puts it back.
   Tap **+ Category**, name it *Important*, then long-press two apps →
   **Categories…** and tick *Important*. **Pass:** the *Important* chip shows
   both; unticking one takes it out, and **Delete category** keeps the apps.
4. **Install / Update (#141).** Covered by section 1.
5. **Mods (#140).** Settings → **Power tools** → **Mods**. **Pass:** each tool
   is a card with an Installed pill, **Download** and **Open**, and folding
   **Compatibility**, **More actions** and **How it works and risks** parts.
   Open **Compatibility** for LSPatch. **Pass:** your apps are sorted into
   *Can be patched*, *Already patched* and *May refuse to run when patched*.
   Tapping **Download** installs only through Android's confirm sheet; skip it
   if you don't want that tool.
6. **GitHub (#142).** Settings → **Accounts & widgets** → **GitHub**.
   [Likely] This build was made without a GitHub sign-in client ID, so it says
   *Sign in with GitHub isn't set up in this build yet* and offers **Use a
   token instead**. That message is a pass for this build. With a token linked,
   tap **Add** on a widget. **Pass:** it lands on the home screen (Android may
   ask once).

## 10. Settings per app (PR #144)

Needs Shizuku (it grants VictorLaunch the permission to change these settings).
Use a harmless setting such as **Animation speed** or **Pop-up notifications**.

1. Run the helper script once. Section 5 shows the current values.
2. Settings → **Power tools** → **Settings per app** → grant the permission
   with **Grant with Shizuku**. **Pass:** it says *Permission: granted*.
3. Long-press a test app → **Settings while open** → set **Animation speed** to
   Off. Open the app. **Pass:** animations stop while it's open.
4. Press Home. **Pass:** animations are back to what they were. Run the helper
   again: section 5 shows the same values as in step 1.
5. While the app is open, change that setting yourself in Android, then go
   Home. **Pass:** your own change stays.
6. If Settings per app ever says an app's settings *haven't been put back
   yet*, tap **Put them back now**. **Pass:** the helper's section 5 matches
   step 1 again. Note it in the table if you see that message at all.

11. **Widget move, resize and look.** Put one VictorLaunch widget (say Device info) and one widget
    from another app (say a clock) on home. On each: **⋮** → **Move or resize**, drag it onto an icon.
    **Pass:** it takes that icon's place. Drag the corner handle one cell right and one down, then tap
    the check mark. **Pass:** it grows by one column and one row, and the other app's widget redraws
    to fit. **⋮** → **Customize look…**: on the VictorLaunch widget pick Mono, Bold, 130%, a red title
    and white text. **Pass:** the widget changes within a second or two. On the other app's widget
    pick a black card at 50%. **Pass:** a half-dark card shows behind it, and the Text section says
    its text can't be changed. Restart the phone. **Pass:** sizes, places and looks are still there.

## 12. Your Dec 24 feedback (PRs #163 to #177, #185, #187)

1. **Fleet page and Install / Update.** **Pass:** MatchVictorious isn't listed. With VictorBots,
   Victorious Browser or ShizukuV installed, each shows under **On this phone, not in the feed**.
   Apps you haven't installed show their real icon where their repo has one (8 of 15 do today).
2. **Mods.** Open Home → Mods. **Pass:** the status row shows tools installed, modules and your root
   manager. Installed Geto and MMRL show **Open** and **Get latest**, not **Download**. The second card
   reads **LSPatch-V**. The module pill turns into a count, or into **Module check failed** with a
   retry button, never stays on "Checking". **About, needs and risks** explains each tool.
3. **My modules.** Tap **More** on the home top bar, then **My modules**. **Pass:** your Xposed modules are listed,
   yours first with **Yours**; **List root modules** shows the folder names or says why it can't.
4. **Airplane toggle.** Network Monitor → toggle airplane (with Shizuku). **Pass:** the result reads
   "airplane on; airplane off" with no SecurityException; if it says "by setting only", note it.
5. **Network Monitor widget and tile.** Add the widget and the Quick Settings tile. **Pass:** the
   widget shows the network type and signal; the tile turns the monitor on and off.
6. **Dock and pages.** Pin apps to the dock. **Pass:** the grid icon disappears; swipe up still opens
   the drawer. Swipe right from the first home page. **Pass:** the widget page opens, empty, with Add cards
   under **Suggested for you** and **Add any widget**; tap **Add** on Security status and allow it.
   **Pass:** it appears under its name; its **⋮** menu → **Taller** grows it and **Remove** takes it away;
   **Home** at the top goes back. Tap **Fleet** above the dock. **Pass:** the Fleet dashboard opens full screen with its
   Install buttons, icons and last-updated lines; **Back to home** and Back both close it. Tap the page dots: Page overview
   opens and **Add page** adds one. **Edit home** (pencil) → **Add widget** opens the widget list.
   **Pass:** the top bar shows Network Monitor, Island, Settings and **More**, and the row above the
   dock never wraps one word per line. Add the DroidCommand AI widget: **Pass:** it shows the Ask box
   and four buttons with icons; made one row tall it keeps Ask, Chat and Toolbox; without
   DroidCommand it shows **Get it**, with the add-on off **Turn on**.
7. **Search bar.** **Pass:** the bar above the dock opens search, the mic starts voice search, the
   assistant opens, and the store button asks which store when you have more than one (tick
   **Always use this store** once, then a long-press asks again). The drawer's search field has the
   same assistant and store buttons.
8. **Island pins.** Pin an Island app to home and to the dock. **Pass:** both show with the work badge
   and open in the work profile; with the Island tab locked, they ask for your fingerprint first.
9. **Widgets.** **Pass:** VictorLaunch widgets are rounded, in your theme colour, with previews and
   descriptions in the picker. **PC keyboard & mouse** opens Victorious Keyboard's screen.

## 13. Low battery alert

1. Settings → **Power tools** → **Low battery alert** → turn on **Remind me
   when battery is low**. On Android 13 or newer, allow notifications.
   **Pass:** the switch stays on and no warning line shows.
2. Set **Alert at** to a level a few points under the battery now, unplug and
   let it drain (or use `adb shell dumpsys battery unplug` and
   `adb shell dumpsys battery set level N`). **Pass:** one *Battery at N%*
   alert shows when it reaches the level, and no second one as it keeps
   dropping.
3. Plug in (or `adb shell dumpsys battery reset`). **Pass:** the alert goes
   away. Unplug and drop to the level again. **Pass:** it alerts once more.
4. Tap the alert. **Pass:** Android's battery screen opens.
5. Force-stop VictorLaunch, then set a level under the threshold with adb.
   **Pass:** the alert still shows within about 15 minutes. [Guessing] Doze can
   push this later while the screen is off.

## 15. Fleet updates keep going in the background

1. Open Install / Update and tap **Update** on a fleet app (allow notifications if asked). Press
   Home right away. **Pass:** a "Updating …" notification shows the download and ends with
   "… is up to date", with no prompt when Shizuku or root is on.
2. Turn Shizuku and root off, then update an app VictorLaunch installed before (Android 12+).
   **Pass:** it installs with no prompt, or a **Tap to finish installing** notification opens
   Android's sheet. On the home screen the sheet may open by itself.
3. Turn off Wi-Fi and data mid-download. **Pass:** the job waits and resumes when you're back
   online, or after 3 tries the notification says why it stopped.
4. **Cancel** in the notification. **Pass:** the download stops and the row shows **Update** again.
   Note the Android version and which route the notification named.

## 18. Arcade, App stores and the fleet app list (PR #183)

Open the drawer. **Pass:** an **Arcade** chip
holds the arcade games you have installed (Dolphin-V, Vita3K, Ship of Harkinian, VictorLink64,
Victor Zombies) and BOZ is not in it. **Pass:** an **App stores** chip holds Play Store and F-Droid
(or whichever stores you have). Long-press any app → **Categories…**. **Pass:** Arcade and App
stores are both offered. On the Fleet page, **Get more fleet apps** → **Edit list** → **Remove**
one app. **Pass:** it leaves the card and the Install / Update screen. On Install / Update, **⋮**
on a row → **Remove from this list**, then tap **Refresh list**. **Pass:** both removed apps come
back.

## Also new since Dec 22 (no separate check needed)

PRs #74 to #116 add folder and dock editing, Undo after removing items, a
Most used row, the New chip, Lock home layout and backup import checks. PRs #124
to #155 also add infinite scroll, the drawer A to Z bar, a dark-theme schedule,
the DroidCommand gesture and drawer mic long-press, and the terminal shortcut. If
anything there looks wrong while you test, add a line to the table.

## 14. Ask DroidCommand about an app, DroidCommand Notes (ROADMAP W6)

Needs the pinned DroidCommand AI from section 4, with a model set up.

1. Long-press any app → **Ask DroidCommand about this app**. **Pass:** the Ask DroidCommand card
   opens with a question naming that app and its package. Tap **Ask**, then **Allow** in DroidCommand.
   **Pass:** the answer shows in the card.
2. Lock an app, then long-press it. **Pass:** the menu has no Ask DroidCommand item.
3. Type "notes" in drawer search. **Pass:** **Open DroidCommand Notes** opens DroidCommand's Notes.
4. On a phone without DroidCommand. **Pass:** the long-press item doesn't show.

## 16. Long-press menu and DroidCommand pairing (PR #204)

1. **Long-press menu fits the screen.** Long-press an app in the dock and one high on home.
    **Pass:** the whole menu sits between the status bar and the navigation buttons, and if it is
    long it scrolls so **Remove from here** and **Uninstall** can be reached.
2. **Pair DroidCommand AI.** Settings → **Fleet** → **Pair DroidCommand AI**. **Pass:** the card says
    in one line whether DroidCommand AI is trusted and shows its key next to the pinned key. Tap
    **Check connection**. **Pass:** it says *Connected* with a DroidCommand AI build that has the status
    bridge (droidcommand-AI PR #555), or says that the build doesn't answer status requests with an
    older one. With a build signed by another key, **Pair DroidCommand AI** asks before trusting it.
## 17. Overnight safety: phone left on home with the screen off

The Dec 24 report: after a night on home the phone was black, the lock screen's PIN pad didn't draw and the screen kept going off; only safe mode got the app off. [Likely] cause, from the code: every fleet status pull bound DroidCommand AI's bridge and only unbound when cancelled, so each answered pull (every 15 seconds from home, and every 15 seconds from the widget alarm, screen off too) left a binding open. Not proven on a phone.

1. Install this build with DroidCommand AI installed and paired. Use home for a minute, then lock the phone and leave it for an hour or overnight.
2. Wake it: the lock screen and PIN pad should draw normally.
3. Over adb, `adb shell dumpsys activity services ai.droidcommand.app | grep -c "ConnectionRecord"` (or look for `com.victorious.launch` under the bridge's connections): at most 1, and 0 with home off screen.
4. `adb logcat -s VictorLaunch/Pull` shows no pile-up; `adb shell dumpsys alarm | grep -A2 com.victorious.launch` shows no 15-second fleet-widget alarm unless a fleet widget is placed (then every 15 minutes).
5. With a work profile made by the Island app (not VictorLaunch): Island screen says VictorLaunch leaves it alone; Clone, Freeze, Offline, Lockdown, Wipe and DroidCommand's Island app control change nothing there. Its apps still show and open.

If the phone glitches again, before safe mode: `adb shell dumpsys meminfo`, `adb shell dumpsys activity processes`, `adb bugreport` while it is happening, then `adb uninstall com.victorious.launch` removes it without safe mode.

## 17. DroidCommand AI asks first

1. Fresh install, or update over a build that had full control on. Settings → **Fleet** →
   **DroidCommand AI full control**. **Pass:** **Always allow without asking** is off.
2. From DroidCommand AI, ask VictorLaunch to open an app. **Pass:** a prompt names the app with
   **Allow**, **Deny** and **Always allow**. **Deny** opens nothing; **Allow** opens it.
3. Ask again and tap **Always allow**. **Pass:** it opens, the Settings switch is now on, and the
   next request runs without a prompt.

## 19. Screens end above the navigation buttons

The Dec 24 report: the bottom of the Mods screen (and other screens) ran under back, home and
recents. [Likely] cause: VictorLaunch targets Android 15 (SDK 35), so Android 15 and later draw it
edge to edge, and the screens only kept clear of the status bar. PR #213 padded the screens opened
over home for the navigation bar; this round adds the camera cutout (landscape) and the keyboard
there, and covers what #213 missed: Guest home, the full-size command palette and app inspector,
and the share picker. Android 14 and older looked right before and should not change.

1. With 3-button navigation, open **Mods** and scroll to the bottom. **Pass:** the last card's
    **More actions** row sits fully above the buttons, nothing is drawn behind them.
2. Do the same on **Settings** (a long page), **Fleet**, **Island**, **Network**, **Help**, **Setup
    guide** and the app drawer. **Pass:** same as step 1.
3. Switch to gesture navigation and repeat steps 1 and 2. **Pass:** the last item ends above the
    gesture handle.
4. Turn the phone sideways on **Settings** and **Mods**. **Pass:** nothing sits under the buttons
    or the camera cutout at either side.
5. In the drawer, tap search so the keyboard opens. **Pass:** the results end above the keyboard.
    On home, the dock does not jump up when a keyboard opens.

## Results

| # | Check | Phone / Android | Date | Result | Notes |
|---|---|---|---|---|---|
| 1 | Fleet installer | | | not run | |
| 2 | Island fix | | | not run | |
| 3 | Hide and Lock | | | not run | |
| 4 | DroidCommand bridge | | | not run | |
| 5 | First-run setup guide | | | not run | |
| 6 | Lock app, Clone to Island, Guest mode | | | not run | |
| 7 | Automatic backups, zip backup, fleet.action.open | | | not run | |
| 8 | Home look and gestures | | | not run | |
| 9 | Redesign: look, Settings, drawer, Mods, GitHub | | | not run | |
| 10 | Settings per app | | | not run | |
| 11 | Widget move, resize and look | | | not run | |
| 12 | Dec 24 feedback fixes | | | not run | |
| 13 | Low battery alert | | | not run | |
| 14 | Ask DroidCommand about an app, DroidCommand Notes | | | not run | |
| 17 | Overnight safety, someone else's Island left alone | | | not run | |
| 18 | Arcade, App stores, fleet app list | | | not run | |
| 19 | Screens end above the navigation buttons | | | not run | |

---
Victorious Framework · VictorLaunch
