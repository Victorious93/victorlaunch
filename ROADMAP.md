# Roadmap — VictorLaunch

Victorious Framework · 2026-12-12. One PR per item. Merging publishes `debug-latest`; since 2026-12-16 the owner's standing rule is to merge each PR once CI is green.

| # | Item | Why | Done when |
|---|---|---|---|
| L1 | Robolectric tests for the exported surfaces (done 2026-12-22: `app/src/test/.../ExportedSurfacesTest.kt`) | `:app` has 0 tests, and `BridgeService` and `FleetThemeProvider` are the parts other apps can reach. | Tests show an unknown package or wrong certificate is refused by both, and CI runs `:app:testDebugUnitTest`. |
| L2 | Bridge check against a live controller | Bridge traffic is documented as unverified. | `node.status.get` round trip with droidcommand-AI recorded on a device, and `docs/external-node.md` updated. |
| L3 | Hide / Lock toggles (done 2026-12-22, not phone-tested) | Placeholder in the manual (Island section). | Toggles work and the placeholder line is gone. |
| L4 | Move logic from `:app` to `:core` (done 2026-12-22: shell builders were already in `:core`; Island command parsing and checks now are too, in `IslandCommands`) | Keeps logic testable. | Island and network command building live in `:core` with tests. |
| L5 | Release-signed build | Only debug builds exist. | Signed release from CI secrets, only when the owner asks. |

## Victorious Store integration (2026-12-31)

- [ ] VST1: recognize the official release and debug package IDs in the existing Store picker and App stores drawer category. Preserve the selected default; no extra permissions, data or background requests. Source implementation and focused tests; full CI and physical acceptance pending.
- [ ] VST2: once VictoriousStore implements and verifies signed standard installation/update support, add an optional package-scoped, user-tapped catalog/detail handoff from Fleet and app long-press. Use the Store's documented explicit intent, validate the installed signer's independent pin before passing any package argument, preserve all standalone install/update flows for absent, unverified or outdated Store builds. No default replacement or automatic installation. Test absence, stale receipt, wrong signer and owner cancellation.
- [ ] VST3: show update availability only from verified signed catalog or authenticated, bounded Store read-only status; unknown/stale data must be labeled. Never share the full installed-app inventory, account data or credentials. Do not add a second installer or scheduler. Keep the Store the owner of its download and update lifecycle.

## Headset (2026-12-17)

| # | Item | Done when |
|---|---|---|
| H1 | Headset connected / disconnected triggers | PR merged and checked on a phone with wired and Bluetooth headsets. |
| H2 | Drawer voice search through the headset mic | PR merged and checked on a phone, including Bluetooth mic routing. |
| H3 | Headset button double / triple / long press (opt-in accessibility) | PR merged, and "Last button press seen" confirmed on at least one phone. |

## Rival features (2026-12-21)

Borrowed from Lawnchair, Kvaesitso, Smart Launcher 6, Nova and Niagara. One draft PR each; merge only on the owner's word.

| # | Item | Seen in | Done when |
|---|---|---|---|
| R1 | Smarter search: calculator, unit converter, web fallback | Kvaesitso, Smart Launcher, Lawnchair, Niagara | PR merged and tried on a phone. |
| R2 | Contacts in search (opt-in permission) | Kvaesitso, Lawnchair, Smart Launcher | PR merged and tried on a phone. |
| R3 | At a Glance strip (date, alarm, next event, charging) | Lawnchair | PR merged and tried on a phone. |
| R4 | Widget stacks | Smart Launcher 6 | PR merged and tried on a phone. |
| R5 | Icon swipe actions | Nova | PR merged and tried on a phone. |
| R6 | Per-app icon from any installed pack | Nova | PR merged and tried on a phone. |
| R7 | Dock widgets, dock background and corner radius | Lawnchair 15 | PR merged and tried on a phone. |

Second round, from Sesame and Nova (merged 2026-12-21 as #60 to #66; none tried on a phone yet):

| # | Item | Seen in | Done when |
|---|---|---|---|
| R8 | App shortcuts in drawer search | Sesame | Tried on a phone. |
| R9 | Rank search by what you open (apps and shortcuts) | Sesame | Tried on a phone. |
| R10 | Phone settings pages in search | Sesame | Tried on a phone. |
| R11 | Your own named shortcuts, with `%s` search links | Sesame | Tried on a phone. |
| R12 | Icon shapes | Nova | Tried on a phone. |
| R13 | Swipe-to-open folders | Nova | Tried on a phone. |
| R14 | Page scroll effects (slide, cube, fade, zoom) | Nova | Tried on a phone; cube direction tuned. |

## Hardening (2026-12-22)

Found while reading the exported surfaces and file inputs after L1 to L4. All merged with CI green; none tried on a phone.

| # | Item | PR |
|---|---|---|
| S1 | Backup import leaves out home items off the grid (a page number could crash the home pager) | #74 |
| S2 | Fleet install checks the APK's package is the row's app (fleet apps share signing keys) | #75 |
| S3 | An extra pin only vouches for its own package in fleet install | #77 |
| S4 | Only VictorLaunch's own buttons refresh its widgets (exported providers ignored refresh) | #78 |
| S5 | Bridge and home screen ignore Bundles they can't unparcel instead of crashing | #79 |
| S6 | Share to fleet forwards only a plain share, never VictorLaunch's own URIs | #81 |
| S7 | CI keeps Robolectric's SDK jars between runs | #80 |
| S8 | Home redraws right after Remove and widget changes | #88 |
| S9 | TalkBack: names read once, badges as notifications, selected tab announced, folder actions labelled | #85, #86, #87 |
| S10 | Locked apps can't be opened from gestures, headset buttons, the bridge, menu shortcuts or search shortcuts without biometrics | #94, #95 |
| S11 | Folder locks actually work (the manual described them, nothing set or checked them) | #96 |
| S12 | Taking a lock off in Settings asks for biometrics | #97 |
| S13 | Icon pack's icon list is read off the main thread at start | #98 |
| S14 | A full dock makes room from hidden or uninstalled entries first and says which app left | #105 |
| S15 | Backup export and import no longer fail on apps or titles with words like "password" (1Password, a folder called "Secret"); field names and token-shaped values are still refused | #116 |

## Next round (2026-12-22)

No new permissions in any of these. One PR each.

| # | Item | Seen in | Done when |
|---|---|---|---|
| N1 | **New** drawer chip: apps installed in the last 7 days, newest first | Niagara, Kvaesitso | PR merged and tried on a phone. |
| N2 | Lock home layout: no drag, remove or add on home until unlocked in Settings | Nova | PR merged and tried on a phone. |
| N3 | Add newly installed apps to home (off by default) | Pixel Launcher, Lawnchair | PR merged and tried on a phone. |
| N4 | Rename home folders (every folder was called "Folder") | Nova, Lawnchair, Pixel Launcher | PR merged and tried on a phone. |
| N5 | Undo after removing something from home | Nova, Pixel Launcher | PR merged and tried on a phone. |
| N6 | Most used apps row at the top of the drawer (asked for by the owner, 2026-12-22) | Pixel Launcher, Niagara | PR merged and tried on a phone. |
| N7 | Take one app out of a folder; hidden apps stay out of folders | Nova, Pixel Launcher | PR merged and tried on a phone. |
| N8 | Add an app to an existing folder from the drawer; New folder no longer pulls in an unrelated home app | Nova, Lawnchair | PR merged and tried on a phone. |
| N9 | Move and remove dock apps from the dock (only the oldest fell off when full) | Nova, Pixel Launcher, Lawnchair | PR merged and tried on a phone. |
| N10 | Move a home icon into a folder from its menu | Nova, Pixel Launcher | PR merged and tried on a phone. |
| N11 | Search ignores accents and treats capitals inside a name as word starts ("yt" finds YouTube) | Kvaesitso, Niagara | PR merged and tried on a phone. |
| N12 | Rearrange home from an icon's menu: move left or right, or to the previous or next page (home had no way to reorder) | Nova, Pixel Launcher | PR merged and tried on a phone. |
| N13 | Reorder apps inside a folder (the first four are its preview) | Nova, Pixel Launcher | PR merged and tried on a phone. |
| N14 | Rename and reorder your own drawer tabs; Delete tab asks first | Lawnchair, Smart Launcher | PR merged and tried on a phone. |
| N15 | Swipe-up actions on dock icons too (the manual said they weren't there yet) | Nova | PR merged and tried on a phone. |
| N16 | Drawer tabs are part of backup export and import, with the same skip, merge and overwrite rules | Nova, Lawnchair | PR merged and tried on a phone. |
| N17 | Per-app icon and name edits and icon swipe actions are part of backup export and import | Nova | PR merged and tried on a phone. |
| N18 | Home gestures, your own search shortcuts and the Dock & icons look settings are part of backup export and import | Nova | PR merged and tried on a phone. |

Later: Quickstep recents and a Lawnchair preference overlay would need the Lawnchair tree (`docs/LAWNCHAIR_REBASE.md`); treat as a separate decision, not a queue item.

Add-ons phases 2 to 4 (owner said "Build them", 2026-12-27): Recent apps and Root modules rows on the Add-ons page, and the DroidCommand AI widget (Chat, Toolbox, Notes, Automation, Ask). QuickSwitch for Recents is not buildable on this tree: QuickSwitch only hands Recents to launchers that ship Quickstep, which needs the Lawnchair tree above. Still open: a VictorLinux PC status widget, which belongs in Victorious Browser (it holds the PC pairing), and DroidCommand recent tasks and pending approvals, which DroidCommand doesn't share yet.

Home and widget redesign (owner OK'd the mockups, 2026-12-30): top bar cut to Network Monitor, Island, Settings and More; the row above the dock is Space, page dots, Fleet and Edit home; the widget page has a Home button, named widgets with a menu, and Suggested for you rows; the DroidCommand AI widget has an Ask box, icon buttons, a one-row layout and Get it / Turn on cards. Not tried on a phone yet.

## Nova 8.1.1 review (2026-12-23)

The owner sent the Nova Launcher 8.1.1 APK to see what VictorLaunch could use. Only the manifest and the settings text were read to list features; no code was decompiled, and no Nova code, layouts, strings, icons or other assets are copied. Each item is rebuilt from scratch in VictorLaunch's own code. Already done or queued from Nova: R5, R6, R12 to R14, N2, N4, N5, N7, N8, N10, N12, N13, N15. One PR each.

No new permissions unless the row says so.

| # | Item | Done when |
|---|---|---|
| V1 | **Home button action** (done 2026-12-23, not phone-tested; page overview waits on V3). While on home, the first Home press returns to the main page; a second press runs an action picked in Settings → **Home gestures** (drawer, search, page overview, none). | PR merged and tried on a phone. |
| V2 | More gesture actions (Done 2026-12-23, not phone-tested: main page, quick settings, show or hide the dock, jump to a page and app shortcut.): jump to a page, go to the main page, expand quick settings (`EXPAND_STATUS_BAR` is already held), show or hide the dock, open an app shortcut. | PR merged and tried on a phone. |
| V3 | (Done 2026-12-23 as a gesture action and a list, not phone-tested; pinch in keeps opening the drawer by default.) **Page overview.** Pinch in (or a gesture action) shows every home page small; add a page, delete an empty page (with Undo), reorder pages, pick the main page. | PR merged and tried on a phone. |
| V4 | (Done 2026-12-23, not phone-tested.) Infinite scroll from the last home page to the first (off by default; the Fleet dashboard stays left of page 1, so wrap goes last → first only). | PR merged and tried on a phone. |
| V5 | (Done 2026-12-23, not phone-tested.) Drawer fast scrollbar with a letter bubble (A to Z), plus **Remember drawer position** and **Close drawer after launch** switches. | PR merged and tried on a phone. |
| V6 | (Done 2026-12-23, not phone-tested.) Folder preview styles: grid (today's four icons), stack, fan, line; and a folder background shape (circle, rounded square, none). | PR merged and tried on a phone. |
| V7 | Dark theme on a schedule (done 2026-12-23, not phone-tested): pick start and end times, or follow the system. Times only; no location. | PR merged and tried on a phone. |
| V8 | (Done 2026-12-23, not phone-tested.) **Auto backup.** Keep the last 5 launcher backups in app storage, made daily and before every import, with the same redaction rules as Export; restore one from a list with the existing preview diff. | PR merged and tried on a phone. |
| V9 | (Covered 2026-12-23 by the drawer's automatic categories, #137, which use the category each app gives Android, on the phone only.) Smart folders: offer drawer tabs built from the category each app gives Android (games, social, maps, audio and so on), on the phone only. Nothing is sent anywhere; Nova uploads categories, VictorLaunch won't. | PR merged and tried on a phone. |
| V10 | (Done 2026-12-23, not phone-tested.) App open animation: system, zoom, fade, slide up. Follows the phone's animation scale. | PR merged and tried on a phone. |
| V11 | (Done 2026-12-23, not phone-tested.) Wallpaper moves with the home pages (off by default). | PR merged and tried on a phone. |
| V12 | (Already there, found 2026-12-23: long-press → **Inspect / extract APK** saves the base and split APKs into a folder you pick.) **Save APK** in an app's long-press menu: copies the installed APK out through the file picker (split APKs saved as a folder or zip). | PR merged and tried on a phone. |
| V13 | (Done 2026-12-23, not phone-tested.) Home status bar: hide it on home, or switch its icons dark for light wallpapers. | PR merged and tried on a phone. |
| V14 | **Recent apps** as a gesture action (done 2026-12-23, not phone-tested). Uses the opt-in accessibility service, which now runs only Lock screen and Recents; you said yes to widening it on 2026-12-23. | PR merged and tried on a phone. |
| V15 | **Terminal shortcut** (done 2026-12-23 as gesture actions and drawer search rows, not phone-tested; a home icon for VictorSuite already works as an app). A gesture action and a home or drawer shortcut that open VictorSuite's terminal or DroidCommand's command screen through their public launch intents, with a short note when the app isn't installed. No shell, command running or new permission inside VictorLaunch. | PR merged and tried on a phone. |

Left out on purpose: Nova's Device Admin screen lock (VictorLaunch already locks through its opt-in accessibility service), hiding the clock (needs `WRITE_SECURE_SETTINGS` granted over ADB), Close app and Relaunch (`KILL_BACKGROUND_PROCESSES` can't stop foreground apps; Shizuku force-stop already exists), usage-access ranking (VictorLaunch counts its own launches instead), crash and usage reporting, cloud shortcut search and music suggestions (third-party accounts and network), the Discover feed page, and licence checks.

## Privacy, containers and DroidCommand (2026-12-23)

The owner asked for per-app hide and lock, a guest profile kept apart from the personal one, apps in a separate container, DroidCommand as the assistant, and more fleet features in the launcher.

Already there (checked in code on 2026-12-23, not phone-tested):

- **Hide** any app from the drawer (long-press → **Hide from drawer**, or Settings → per-app **Hide**).
- **Lock** any app behind fingerprint or PIN (Settings → per-app **Lock**). Every way VictorLaunch opens it asks first: tap, gesture, icon swipe, headset button, search (#94 to #97).
- **Island work profile**: a separate Android profile with its own app copies and data. Settings' per-app menu has **Clone to Island**, **Freeze in Island** and **Thaw in Island**.
- **Fleet bridge**: DroidCommand can already read status, list and launch apps, open panels and export or import settings, through the pinned, tested op list.

Limits, plainly: a launcher can't create an Android secondary user or guest user; that needs the system or a device owner, which VictorLaunch isn't and won't ask to become without the owner's say-so. Becoming the phone's default assistant (the long-press-power or corner-swipe assistant) is DroidCommand's job, through its own voice interaction service; that goes on droidcommand-AI's roadmap, not this one.

| # | Item | Done when |
|---|---|---|
| W1 | (Done 2026-12-23, not phone-tested.) **Lock app** and **Unlock app** in every app's long-press menu (today only in Settings); unlocking asks for fingerprint or PIN first. | PR merged and tried on a phone. |
| W2 | (Done 2026-12-23, not phone-tested.) **Guest mode**: home and drawer show only apps you allow; Settings, the drawer's other apps, editing and the fleet tray stay behind fingerprint or PIN until you leave guest mode. It is a launcher view, not a separate Android user: apps keep their own data and notifications still show. | PR merged and tried on a phone. |
| W3 | (Done 2026-12-23, not phone-tested.) **Clone to Island** in the app's long-press menu when a work profile exists, plus a short note on what Island separates (app data, accounts, notifications can be paused) and what it doesn't. | PR merged and tried on a phone. |
| W4 | (Done 2026-12-23, not phone-tested.) **Ask DroidCommand**: a gesture action and a long-press on the drawer's mic that open DroidCommand's chat through its public `OPEN_CHAT` action. VictorLaunch passes no audio or text. | PR merged and tried on a phone. |
| W6 | (Done 2026-12-24, not phone-tested.) **Ask DroidCommand about this app** in long-press menus (fills the Ask DroidCommand card from #196 with a question naming only the app and package; hidden for locked apps and without a pinned DroidCommand), and "notes" in drawer search opens DroidCommand's Notes. | PR merged and tried on a phone with DroidCommand. |
| W5 | (Done 2026-12-23 as `fleet.actions.list` and `fleet.action.open`, which always waits for Allow on the phone and never opens VPN switches; not tried with DroidCommand.) Fleet actions through the bridge: let DroidCommand read the fleet apps' public actions (the ones already in long-press menus) and open one, only via the pinned, tested op list and the existing on-phone confirm for anything that changes the home screen. | PR merged, bridge tests cover the new op, tried with DroidCommand on a phone. |

For droidcommand-AI's roadmap (not built here): register DroidCommand as a `VoiceInteractionService` / `ACTION_ASSIST` handler so it can be picked as the default assistant.

**Inactivity wipe of the Island profile** (owner's ask, 23 to 24 Dec 2026): if the phone isn't unlocked for a set time (default 72 hours), VictorLaunch erases the Island work profile. DroidCommand is the control panel; VictorLaunch counts down and runs the erase. The countdown logic is built (`core/island/InactivityWipe.kt`); the Android wiring and the DroidCommand settings come next. Plan, facts and open questions: [`docs/INACTIVITY_WIPE.md`](docs/INACTIVITY_WIPE.md).

## Settings per app (2026-12-23)

The owner asked whether VictorLaunch needs Geto's capabilities (JackEblan/Geto, GPL-3.0-only): changing Android's system, secure and global settings for one app and putting them back afterwards, for example hiding developer options while a banking app is open. Today the Mods card downloads stock Geto, grants it `WRITE_SECURE_SETTINGS` through Shizuku and opens it.

Plan: build it into VictorLaunch rather than forking Geto as a separate app. The launcher already sees when you open an app and when you come back home, so it can apply and undo the settings itself. Geto is credited for the idea; the code is VictorLaunch's own, so nothing needed copying.

| # | Item | Done when |
|---|---|---|
| G1 | (Done 2026-12-23, not phone-tested.) **Settings per app**: in an app's long-press menu, pick settings to change while it is open (developer options, USB debugging, animation scale, stay awake, and so on). VictorLaunch applies them when it opens the app and restores the old values when you return home or the app leaves the screen. Needs `WRITE_SECURE_SETTINGS`, granted once through Shizuku or ADB; without it the menu explains why it's off. Saved values are restored after a reboot or crash. | Core logic unit-tested, PR merged and tried on a phone. |

## Modification Center integration

Coordinated with [VictorRoot’s implementation plan](https://github.com/Victorious93/VictorRoot/pull/23). Done 2026-12-25 (`core/.../mods/ModificationCenter.kt`, `app/.../mods/VictorRootIntegration.kt`, `ModsScreen.kt`), unit- and Robolectric-tested, not phone-tested. Standalone Mods behavior remains available.

1. (Done 2026-12-25, not phone-tested.) Preserve the Mods screen and existing manager actions. Add an optional VictorRoot entry after a package and signing certificate check.
2. (Done 2026-12-25, not phone-tested.) Show last verified framework status with its timestamp. Missing, stale or denied evidence displays `Unknown`. Root is never requested during launcher startup.
3. (Done 2026-12-25, not phone-tested.) Route system changes to Vector-V management and single-app rootless work to LSPatch-V through explicit user actions. Approval, signing and recovery stay in the appropriate manager.
4. (Done 2026-12-25, not phone-tested.) Unit and Robolectric tests cover absent, mismatched, outdated and verified VictorRoot installations and verify Home, dock, app drawer, Geto and MMRL remain usable and independent in every case.

## Owner feedback (2026-12-24)

All done 2026-12-24 and merged on green CI; none phone-tested.

| # | Item | PR |
|---|---|---|
| F1 | Fleet list: no standalone apps, VictorBots and ShizukuV known, installed apps the feed lacks listed | #163, #168 |
| F2 | Mods: Open when installed, module check can fail and retry, LSPatch-V naming, Vector manager detected | #164 |
| F3 | Airplane toggle without the protected broadcast | #165 |
| F4 | Dock drawer button hides once apps are pinned | #166 |
| F5 | Fleet page Back to home, pages button, clearer page line | #167 |
| F6 | What each root tool does, needs and risks | #169, #177 |
| F7 | My modules screen and button | #170, #175 |
| F8 | Real icons for fleet apps that aren't installed | #171 |
| F9 | Network Monitor home widget | #172 |
| F10 | Search bar above the dock and in the drawer, with an app store picker | #173, #177 |
| F11 | Rounded themed widgets with picker previews | #174 |
| F12 | Island apps pinned to home or the dock show and open in the work profile | #176 |

Still open: the swipe back from the Fleet page (no cause found in code, needs a phone), and feed entries for VictorBots, ShizukuV and Victorious Browser plus PNG icons in seven repos, which belong to other repos.

## VictorSpaces and launcher modules

Start with Personal and Developer. Keep Home usable offline and without fleet apps.
A Space changes presentation only. Guest restrictions, app locks, profile boundaries
and global permissions must still apply. Keep root and Xposed management in My modules.

1. (Done 2026-12-25, unit-tested, not phone-tested.) Core policy. Resolve an active Space and visible panels from
   trusted availability and user choices. Safe mode suppresses all optional panels.
2. (Done 2026-12-25, Robolectric-tested, not phone-tested.) Storage. Treat the current layout as Personal without rewriting it. Store each
   new layout under a stable ID (`spaces.developer.*`). Commit the active ID only after loading succeeds, refusing corrupt JSON.
3. (Done 2026-12-25, emulator-tested, not phone-tested.) Home. Space picker on Home (tap the current Space beside the page label, or long-press the label) with independent docks, dock widgets, folders and pages.
   Respects layout lock and waits for Undo and pending widget setup while keeping horizontal paging intact.
4. (Done 2026-12-25, unit- and Robolectric-tested, not phone-tested.) Recovery. Local restore points are available from each Space picker. Review the
   saved item counts before swapping layouts. The previous layout becomes the next
   restore point. Changed home widget IDs or layout lock block the swap. The dock
   widget, permissions, privacy settings and other Space are untouched.
   Export versioned layouts without secrets or grants. Preview imports,
   retain the last working layout and offer safe startup after repeated failures.
   Settings → Setup & backup → VictorSpaces recovery exports Personal and Developer layouts (schema version 1, no widgets,
   privacy, pairing or keys), previews an import before applying it and refuses corrupt or unsupported files unchanged.
   The layouts from before an import are kept as the last working layout for a one-tap roll back. Three Home starts in a row
   that never draw, within 10 minutes of each other, open Safe Mode (Personal, optional panels hidden) with a banner to
   restore the last working layout or exit Safe Mode.
5. Optional panels. Personal and Developer now have independent Search, Shelf and
   Developer tools buttons, disabled by default. Shelf supports one local note per
   Space. Reminders and broader search are future work. Validate
   companion package and certificate before marking Fleet or AI available.
   Recheck access on every action. Never execute a command on Space selection.
6. Expand after phone checks. Add Gaming, Fleet, AI, Vehicle, Private and Islamic
   templates, then themes, gestures, routines and widget stacks. Private requires
   real profile isolation for protected content. Keep AI execution in DroidCommand
   and privileged management in VictorRoot with explicit user actions.

## App names in Pilot requests (2026-12-24, planned)

- [ ] P1. Resolve a spoken app name or owner alias locally against launchable entries visible in the selected profile. Reuse drawer search and Island profile handling. Show a chooser for duplicate labels and unclear matches. Keep hidden apps out of suggestions.
- [ ] Give DroidCommand only the selected component and profile through an approved handoff. Recheck installation and profile availability at launch. Choosing an app grants no permission to act inside it.

Test two apps named Notes, personal and work copies, a locked profile, a removed app and an offline alias. Expect no silent profile switch, inventory upload or substitute launch. Confirm the foreground target before Pilot continues.

Reference — [OpenUltron review](https://github.com/codeWithNitish01/OpenUltron/tree/81de965a08a1bfbfb7838745d6d1d7ab04ad233a).

Regression to check before Pilot handoff — [the emulator run on #225](https://github.com/Victorious93/victorlaunch/actions/runs/51692396878/job/159794845149) reported Home still in focus after tapping Contacts in Island. The [refreshed #225 run](https://github.com/Victorious93/victorlaunch/actions/runs/51889346415/job/160427225276) and [CI548](https://github.com/Victorious93/victorlaunch/actions/runs/51899271251/job/160459502850) passed `WorkProfileLaunchTest` with Contacts in work user 10. Warm-profile repetition and physical-device verification remain outstanding. Require Contacts in the selected work user. If Home retains focus, report an unverified launch and stop without retrying in Personal.


## Network Monitor and optional VictorSignal integration

- [ ] Keep standalone signal, transport and downgrade indicators. Preserve existing settings and controls until replacement behavior is tested.
- [ ] Add an optional shortcut to VictorSignal and an authenticated read-only summary with source and age. Show unavailable or stale data explicitly. Test missing, outdated, untrusted and uninstalled providers.
- [ ] Display current band, rate, profile and advisory summary only when supplied and allowed. Keep sensitive details off the lock screen. Avoid duplicate alerts when users opt into a handoff.
- [ ] Open VictorSignal for Shield details, profile confirmation, band selection and recovery. Keep modem changes and privileged diagnostics out of the widget. Never export subscriber identifiers, raw cell IDs or location.

## Victorious Continuity

Planned under the [shared fleet roadmap](https://github.com/Victorious93/fleet-manifest/blob/main/ROADMAP.md#victorious-continuity). Phase numbers follow the fleet plan.

- [ ] **Phase 4.** Add a device picker for now-playing controls. Display the selected media session and disable unavailable actions. Keep coordinated locking a separate opt-in shortcut with a named target list and confirmation. Never offer remote unlock.
- [ ] Test two active players, a stale target and a revoked lock grant. Only the selected player should pause. Report partial lock failures per device without retrying later.

## Mobile AI · optional quick actions in Spaces

Planned · 26 December 2026 · [Fleet comparison protocol](https://github.com/Victorious93/fleet-manifest/blob/main/docs/specs/MOBILE_AI.md)

- [ ] Let the owner add shortcuts for selected-text rewrite, translation, transcription and image questions. Discover installed capabilities and show unavailable actions as disabled with a setup link.
- [ ] Preview the destination app and processing location before handoff. Use explicit intents and temporary access to the selected item only. Keep sensitive text out of shortcuts, recents and the lock screen.
- [ ] Test a missing provider, a revoked URI, a cancelled handoff and switching Spaces. None may silently choose a remote provider or launch an action twice.
