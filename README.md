<p align="center">
  <img src="docs/assets/banner.svg" alt="VictorLaunch: neon cyan-to-magenta ring on dark charcoal" width="100%">
</p>

<p align="center">
  <a href="https://github.com/Victorious93/victorlaunch/actions/workflows/android.yml"><img alt="Android CI" src="https://github.com/Victorious93/victorlaunch/actions/workflows/android.yml/badge.svg?branch=main"></a>
  <a href="LICENSE"><img alt="License: GPL v3" src="https://img.shields.io/github/license/Victorious93/victorlaunch?color=00E5FF"></a>
  <a href="https://github.com/Victorious93/victorlaunch/releases/tag/debug-latest"><img alt="Latest debug release" src="https://img.shields.io/github/v/release/Victorious93/victorlaunch?include_prereleases&label=debug%20release&color=FF2BD6"></a>
</p>

# VictorLaunch

VictorLaunch is the Victorious fleet's own home-screen launcher, written from scratch in Kotlin and Jetpack Compose.

**VictorLaunch works as a standalone launcher; no other fleet apps are required.** Fleet
features (status tray, fleet dashboard, fleet long-press actions, share targets) light up
only for fleet apps that are actually installed, and show "no data" or hide themselves
otherwise.

**Download:** the latest debug APK is the `debug-latest` pre-release,
[releases/tag/debug-latest](https://github.com/Victorious93/victorlaunch/releases/tag/debug-latest).
CI rebuilds and republishes it on every push to `main`. It is a debug-signed build, not a
release build.

**Package id:** `com.victorious.launch` · minSdk 26 · targetSdk 35

## What it is

A HOME activity with a paged workspace, dock and app drawer, a status tray that **only**
reads the controller's `node.status.get`, an Island work profile, and an `EXTERNAL_NODE`
bridge so [droidcommand-AI](https://github.com/Victorious93/droidcommand-AI) (`ai.droidcommand.app`)
can read its status and, subject to the gates documented there, ask it to act. The bridge is a Messenger
service (`com.victorious.launch.action.BRIDGE`) authorized by package + signing
certificate. See [`docs/external-node.md`](docs/external-node.md). Live traffic against a
running controller is documented there as unverified.

## Features

Each item below exists in the code; the manual ([`docs/MANUAL.md`](docs/MANUAL.md)) has the
step-by-step version.

| Feature | What it does |
|---|---|
| **Space shortcuts** | Tap the current Space → Edit shortcuts to add Search, Shelf or Developer tools above the dock. Each Space keeps its own buttons and one local note. [Instructions](docs/MANUAL.md#shortcuts-for-each-space) |
| **Dev panel** | Wireless debugging toggle, quick developer toggles, animation scales, and a logcat viewer with filters and export. Writes go through `WRITE_SECURE_SETTINGS`, Shizuku, or opted-in root. See [`docs/developer-tools.md`](docs/developer-tools.md). |
| **App inspector** | Long-press an app, then Inspect app: versions, SDK levels, install source, signing certificate SHA-256, permissions, component counts. Extract APK copies the base APK and splits into a folder you pick. |
| **Command palette** | Type `>` in drawer search. Run commands through Shizuku, opted-in root, or Termux `RUN_COMMAND`, with saved commands and a confirm step for destructive-looking commands. Every run is an explicit tap. |
| **GitHub widgets** | Pull requests, Actions, and releases home-screen widgets backed by `api.github.com`. The token is kept in encrypted preferences and never exported. |
| **Device widgets** | Device info, root status, and CPU / RAM / battery widgets. The Resources widget shows CPU (usage when readable, otherwise the core count) with the clock range, memory and storage, and battery and thermal. A short slot, such as one home row, uses tighter padding and folds the last rows together so no row is cut off; a tall slot shows three rows. Readings that can't be read are left out instead of showing "n/a". |
| **Widget page** | Swipe right from the first home page: starts empty, with Suggested for you rows for installed fleet widgets (Pyra Claw, VictorLinux PC, DroidCommand AI, Router VPN, Security status, VictorBots, DroidCommand status) and Add any widget for any Android widget. |
| **Victorious Store integration** | Home or drawer search-bar Store button lists installed [Victorious Store](https://github.com/Victorious93/VictoriousStore) release and debug packages. Choose it, optionally remember the choice, and find it under App stores in the drawer. Opens the store's own screen only; no permissions, app inventory sharing, installation or update handoff. Store is still a preview; existing Install / Update remains available. |
| **Fleet dashboard** | Opens from the **Fleet** button above the dock: install state, version, update-available (from the fleet feed), optional running state (needs usage access), and Mesh / VPN / Browser / Messaging tiles from the controller's tray. |
| **Trackpad page** | A Home page after the last home page, on by default (Settings → Dock & icons → Trackpad page, with pointer speed and acceleration). A large pad with a neon cyan-to-magenta ring on dark charcoal: drag to move the pointer, tap to left click, two-finger tap to right click, two-finger drag to scroll, double-tap and hold to drag. Left, Middle and Right buttons sit under the pad, then a Keyboard button that opens the phone keyboard; the pad shrinks to the space above the keyboard, typed characters go as text and Backspace, Enter, arrows, Tab and Esc as keys. A status chip shows USB, Bluetooth or not connected. Input goes to Victorious Keyboard over its HID link, only after the keyboard's signing certificate is checked, and nothing is sent while no PC is connected. Swiping outside the pad changes pages. The Victorious Keyboard side of the link is not built yet, so the page shows "Victorious Keyboard isn't connected yet". Not tried on a phone or with a PC. |
| **Update VictorLaunch from inside VictorLaunch** | Settings → Setup & backup → Update VictorLaunch → **Check for updates** reads the public fleet feed (`fleet-manifest` on GitHub Pages, no sign-in or token) and compares the published build with the installed one: version code and name, then the APK SHA-256 and publish time, because every debug build so far is version 1 / 0.1.0. **Download and install** saves the APK to the cache with a progress bar, checks the SHA-256 and that it is signed by the same key as the installed app, then Android asks you to confirm. If "Install unknown apps" is off, a button opens that setting. A quiet check runs at most once a day (switchable) and shows a neon banner on Home with Update and Later. The feed URL can be changed to another https link on `victorious93.github.io` or `raw.githubusercontent.com`. After the update, Home comes back. |
| **Install your apps** | Settings → Install / Update lists every app in your fleet feed with an Install or Update button. Each download comes only from that app's own GitHub release, is checked against its checksum and pinned signer, and Android asks you to confirm. |
| **Fleet long-press actions** | Extra actions for known fleet apps using only public intents and shortcuts the target app publishes. |
| **Layout backup / restore** | Export launcher preferences through the system file picker; import runs a dry-run with a preview diff and needs confirmation. Secrets and risky switches are never written or enabled by an import. |
| **Theme gallery** | One-tap palettes, including Neon ring (charcoal `#0B0F1A`, cyan, magenta), plus icon-pack previews. Published to fleet apps through a read-only provider. |
| **Notification badges** | Opt-in icon dots and long-press previews via a notification listener. Content stays in memory only. Off until you enable it and grant notification access. |
| **URL tools** | Offline safety check, optional VirusTotal scan (your own key, only on tap), redirect expand, is.gd shorten, tracking-parameter cleaner, QR code. Also a share / Open-with target. |
| **Smarter search** | Drawer search also does math (`2*(3+4)`, `sqrt(81)`) and unit conversion (`5 km to mi`, `70 f to c`) on the phone, plus a "Search the web" row that opens your words on DuckDuckGo, Brave, Startpage, Google, Bing, Ecosia, Kagi, Wikipedia, the phone's search app or a custom engine, only when tapped. Settings → Search. |
| **Icon shapes** | Circle, squircle, rounded square, square or teardrop for every app icon. |
| **Swipe-to-open folders** | A home folder can act like its first app: tap opens the app, swipe up opens the folder. |
| **Page scroll effects** | Slide, cube, fade or zoom between home pages. |
| **Dock widgets and style** | Long-press the dock to put a widget above its icons. Dock & icons sets the dock background on or off, its corner radius and opacity, and dock labels. |
| **Per-app icons and labels** | Long-press an app → Edit icon and label: rename it, or pick its icon from any installed icon pack, searchable by name. Applies on home, dock, drawer and folders; Reset undoes it. |
| **Icon swipe actions** | Long-press a home-screen app → Swipe-up action: a swipe up on that icon opens another app, the drawer, search, notifications, the fleet tray or locks the screen, while a tap still opens the app. |
| **Widget stacks** | Several widgets in one home-screen spot; swipe up or down to move between them. Each widget's ⋮ menu makes a stack, adds to it, or removes a widget or the whole stack. |
| **Edit home widgets** | Long-press a home widget to open edit mode: a glowing outline and a small menu with **Remove**, **Resize**, **Reconfigure** (only when the widget has a configure screen) and **Done**. Keep holding and drag, or drag afterwards, to move it onto free cells. It snaps to the grid and will not overlap another item. |
| **At a Glance** | A strip on the first home page with the date, next alarm, next calendar event (opt-in, needs Calendar) and charging or low battery. Tap a line to open the matching app. Settings → At a Glance. |
| **Contacts in search** | Optional, off by default. Drawer search lists up to three matching contacts by name or number, with Call and Text buttons that open the dialer or messaging app with the number filled in. Needs Contacts permission, asked after an explanation; nothing is stored. |
| **App shortcuts in search** | Drawer search finds the shortcuts apps publish (a Spotify playlist, a Slack channel, a Maps destination) and opens them with one tap, Sesame style. Needs VictorLaunch as the default home app. |
| **Rank by what you open** | Drawer search puts the apps you open most first among equal matches; counts fade over weeks and stay on the phone. |
| **Settings in search** | Typing wifi, bluetooth, hotspot, dnd or dev offers that page of the phone's Settings app, Sesame style. |
| **Your own shortcuts** | Name a link (with an optional `%s`) and open it from drawer search, like `yt cats`, Sesame style. |
| **Voice search** | Mic button in drawer search. "Open X" opens the top match, "command X" fills the command palette (you still tap and confirm), anything else searches. Uses the headset mic when one is connected. Optional mic permission, asked after an explanation; listens only after a tap. |
| **Headset triggers** | Settings → Home gestures → Headset: pick an action for "headset connected" and "headset disconnected" (wired, USB-C or Bluetooth). Off until you choose one; app launches run only while the home screen is in front. Double, triple and long presses of a wired or USB headset button can run actions too, through the opt-in "VictorLaunch headset buttons" accessibility service. |
| **Hide and lock apps** | Hide apps from the drawer, and lock an app or a home folder behind your fingerprint or PIN from its long-press menu. Locked apps also refuse remote launches over the bridge. |
| **Guest mode** | Settings → Guest mode: a home screen with only the apps you pick and no drawer, dock, search or settings; needs a screen lock to start and your fingerprint or PIN to leave. It is a launcher screen, not an Android guest user. |
| **Island clone** | Long-press an app → Clone to Island to install a copy in the work profile, through the same signature-guarded command as the Island screen. |
| **Automatic backups** | A daily copy of your launcher settings, plus one before every import or restore, kept on the phone (last 5). Settings can restore one through the same preview as a file. |
| **Home look** | Hide the status bar on home or use dark status icons, a wallpaper that moves with the pages, an app open animation (Zoom, Fade, Slide up or None), folder preview styles (Grid, Stack, Fan, Line) and folder backgrounds, infinite scroll and a dark-theme schedule. |
| **Gestures and the Home button** | Any home gesture, or Home pressed on the main page, can open the drawer, search, an app or one of its shortcuts, Recent apps, quick settings, the VictorSuite terminal, the DroidCommand toolbox or chat, jump to a page, go to the main page, show or hide the dock, or lock the screen. |
| **Page overview** | Reorder home pages, add an empty page, delete an empty one with Undo, and pick the main page home opens on. |
| **Drawer extras** | Most used row, New chip for recent installs, A to Z scroll bar, remember position, close after launch, and categories you can correct per app. Drawer chips include **Browsers**, **Messaging**, **Photos & Camera** and **Files**. A fleet app shows under **Fleet** and also under its normal chip, for example Victorious Browser under Fleet and Browsers. |
| **Add-ons** | The Add-ons page lists **Recent apps** (opens Home gestures) and **Root modules** (opens Mods). The DroidCommand assistant add-on has a home widget with **Chat**, **Toolbox**, **Notes**, **Auto** and **Ask**. Each button re-checks that add-on and DroidCommand's signature when tapped. Without a trusted DroidCommand it opens fleet Install / Update. |
| **Settings per app** | Long-press an app → Settings while open: developer options, USB or wireless debugging, animation speed and more change only while that app is open and come back when you return home. Needs `WRITE_SECURE_SETTINGS`, granted once through Shizuku. |
| **DroidCommand fleet actions** | DroidCommand can list the fleet apps' long-press actions (`fleet.actions.list`) and open one (`fleet.action.open`) only after you tap Allow on the phone. VPN switches are never opened this way. |
| **Mesh / Router VPN toggles** | Mesh VPN on/off (Victorious Mesh) and Router VPN on/off (VictorMango) in fleet long-press and the dashboard tiles. Shown only when the target app's published shortcut or intent resolves at runtime; never a silent toggle and not a bridge op. |

Also included: the Island work profile, gesture actions, a drawer with fuzzy search and
categories, fleet status widgets, share-to-fleet targets, one-tap fleet install/update from
your fleet feed, a gated Network Monitor, and gated Shizuku and Mods integrations (details below).

## Victorious fleet

VictorLaunch is part of the [Victorious Framework](https://victorious-framework.pages.dev), a family of Android and PC tools by Victorious. **It works standalone; fleet integrations are optional.** Related: [droidcommand-AI](https://github.com/Victorious93/droidcommand-AI) (fleet controller), [fleet-manifest](https://github.com/Victorious93/fleet-manifest). The roster is in [victorious-fleet](https://github.com/Victorious93/victorious-fleet) and live status is in [fleet-manifest](https://github.com/Victorious93/fleet-manifest).

### Fleet apps available for download

The download list follows the live fleet feed from [fleet-manifest](https://victorious93.github.io/fleet-manifest/fleet-manifest.json). VictorLaunch ships a bundled copy of that feed, `core/src/main/resources/com/victorious/launch/core/fleet/fleet-catalog.json`, and uses it on the Fleet page and on Settings → Install / Update until the phone has saved the live feed. After that, the saved live feed is used, as before. Refresh the bundled copy with `python3 scripts/refresh-fleet-catalog.py` (`--check` fails when it is out of date). The script reads only public data and keeps an app only when GitHub confirms, without signing in, that its repo is public.

Private repos are never listed. Team Victorious (`com.victorious.teamvictorious`) is private and is always left out, and a feed entry whose repo is private is dropped.

Bundled copy from the feed generated 2026-12-27T19:08:45Z (15 apps):

| App | Package | Repo | Release |
|:--|:--|:--|:--|
| DroidCommand AI | ai.droidcommand.app | [Victorious93/droidcommand-AI](https://github.com/Victorious93/droidcommand-AI) | v0.1.11 |
| EDL Commander | ai.edlcommander.companion | [Victorious93/EDL-Commander](https://github.com/Victorious93/EDL-Commander) | v0.1.0-debug |
| HackerAI Commander | ai.hackerai.companion | [Victorious93/HackerAI-Commander](https://github.com/Victorious93/HackerAI-Commander) | v0.2.0 |
| Pyra Claw | com.victorious.pyraclaw | [Victorious93/pyra-claw](https://github.com/Victorious93/pyra-claw) | v0.1.0-debug |
| RootForge OS (Android host) | ai.rootforge.os.debug | [Victorious93/rootforge-os](https://github.com/Victorious93/rootforge-os) | v0.3.2 |
| VictorFiles / File-Manager | ai.victorious.filemanager.debug | [Victorious93/VictorFiles](https://github.com/Victorious93/VictorFiles) | v0.1.2 |
| VictorGPS | com.victorious.gps | [Victorious93/victorgps](https://github.com/Victorious93/victorgps) | v0.1.0-debug |
| Victorious Keyboard | com.victorious.keyboard.debug | [Victorious93/Victorious-Keyboard](https://github.com/Victorious93/Victorious-Keyboard) | v0.1.0-debug-40ff9765 |
| Victorious Mesh | com.victorious.mesh | [Victorious93/victorious-mesh](https://github.com/Victorious93/victorious-mesh) | v0.1.0-debug |
| VictorLaunch | com.victorious.launch | [Victorious93/victorlaunch](https://github.com/Victorious93/victorlaunch) | debug-latest |
| VictorMango | com.victorious.mango | [Victorious93/victormango](https://github.com/Victorious93/victormango) | v0.1.0-debug |
| VictorSMS | com.victorious.sms | [Victorious93/victorsms](https://github.com/Victorious93/victorsms) | v0.4.0 |
| VictorSpoof | com.victorious.spoof | [Victorious93/victorspoof](https://github.com/Victorious93/victorspoof) | v0.1.1-debug |
| VictorSuite | com.termux | [Victorious93/VictorSuite](https://github.com/Victorious93/VictorSuite) | v0.118.3.65 |
| VictorTaskbar | com.victorious.taskbar | [Victorious93/victortaskbar](https://github.com/Victorious93/victortaskbar) | v0.1.0-debug |

## Contributing

Issues and pull requests are welcome. Keep changes focused, match the existing code style, never commit secrets or release keys, and keep fleet integrations optional. Open a PR against the default branch and wait for CI to pass.


## License and credits

VictorLaunch is licensed under the **GNU GPL v3.0** (see [`LICENSE`](LICENSE),
[`NOTICE`](NOTICE), [`THIRD_PARTY.md`](THIRD_PARTY.md)).

VictorLaunch is its own code. No Lawnchair, Launcher3 or Nova Launcher source or assets are in
this repository, and its git history shows none were ever added. It uses Android's public launcher APIs (`LauncherApps`,
`AppWidgetHost`, `UserManager`) and reads icon packs through the public intents that icon packs
made for ADW, GO and Nova launchers publish, so those packs work here too. The Island work-profile
idea is credited to [Island](https://github.com/oasisfeng/island) (GPL-3.0); no Island source is
included. Libraries it really uses, such as AndroidX and Shizuku-API, are listed in
[`THIRD_PARTY.md`](THIRD_PARTY.md).

## Honesty

VictorLaunch's paged home, folders, widgets, icon-pack support and
gestures are its own Kotlin code. A system recents screen (Android's
Quickstep) is not part of it. Nothing here was tested on a phone by the
sessions that wrote it.

Shizuku: this tree ships an **embed skeleton** (`shizuku-embed/`) plus a
**client of the stock Shizuku app**. The native starter, pairing UI, and
in-process server are **not** vendored. Privileged freeze/hide/force-stop
and Island shell ops are real command builders + a Shizuku `UserService`,
gated behind an explicit Settings toggle. See `shizuku-embed/README.md`.

Mods: a gated **Mods** screen for LSPosed, LSPatch, Geto, and MMRL
(all GPLv3). Full engines are **not** vendored (`mods-embed/` skeletons
+ stock-app clients). Geto is identified as JackEblan/Geto
(`com.android.geto`) at **90% confidence**. See `mods-embed/README.md`.

Share sheet targets (VictorSMS, Browser, File Manager, DroidCommand AI)
only appear for installed apps whose package+cert is pinned.

Fleet status AppWidgets (mesh/VPN, browser, messaging, health) reuse
the status-tray pull (15 s, fresh/stale/drop).

Shared fleet theme: Settings is the source of truth (light / dark /
neon / Material You). Exported read-only ContentProvider + explicit
change broadcast, gated by package+cert (signature permission is
declared but is not enough — the fleet does not share a signing key).
Launcher icons honor monochrome / tint / icon packs. See
`docs/specs/FLEET_THEME.md`.

Island: profile-owner work profile with clone / freeze / unfreeze,
offline (DPM restrictions + Quiet mode; does **not** drop packets),
and lockdown (freeze all + pause). Wipe requires an in-app confirm.
**Island firewall** (optional): on the Island screen, **Island firewall** opens a screen inside Island where
you tick Island apps to cut off the internet. Island's copy runs a VPN that only those apps go into and drops
what they send; other Island apps and personal apps go around it, and nothing is forwarded or logged. Android
asks you to allow the VPN the first time. An empty pick never starts it, because Android would then send every
Island app into the VPN. Not yet run on a phone.

Fleet install: Settings → Install / Update reads the live fleet feed
(Victorious93/fleet-manifest on GitHub Pages) when you open it. **Install** or **Update**
downloads that app's APK from its own GitHub release, checks its SHA-256 against the feed and
its signer against the pin built into VictorLaunch, then Android asks you to confirm. All 16
apps in the feed are pinned. A local manifest and a local APK still work offline.

Network Monitor: gated `TelephonyCallback` / `PhoneStateListener` for
RAT, signal, cell ID, and 2G-drop alerts. RAT lock needs Shizuku/root
and is **not** universal. Cell/band lock is not written. Fleet read op:
`network.status`.

## Build

```bash
./gradlew assembleDebug
```

Needs JDK 17 and the Android SDK (platform 35).

Debug builds sign with a **gitignored** `keystore/victorlaunch-debug.jks`
(CI: `VL_DEBUG_KEYSTORE_B64` + password secrets). The public cert
SHA-256 is in `keystore/README.md`. If the JKS is missing, Gradle
falls back to the default Android debug key and warns. Release signing
is environment-only (`VL_RELEASE_*`). Never commit a keystore or its
passwords. The old committed debug cert `1B:06:A8:…:BA:CA` is **REVOKED**.

CI runs `./gradlew assembleDebug` on pulls and on `main`, and uploads
the APK.

## Docs

- `docs/MANUAL.md` — user manual (also the in-app Help screen)
- `docs/TESTING.md` — phone test list: what to try, in what order, and what a pass looks like
- `ARCHITECTURE.md` — modules, outside-facing surfaces, and how the main features are built
- `ROADMAP.md` — what is planned and what is done (nothing marked done is phone-tested yet)
- `docs/fleet-manifest.md` — local fleet update manifest (schema v1)
- `docs/external-node.md` — Messenger bridge v1.1
- `docs/ROOT_MODULE.md` — optional Magisk / KernelSU / APatch module that installs VictorLaunch as a privileged system app (not required)
- `docs/LAWNCHAIR_REBASE.md` — an older plan to rebase onto Lawnchair; not done, and nothing from Lawnchair is in the tree
- `shizuku-embed/README.md` — Shizuku client fallback + embed plan
- `mods-embed/README.md` — LSPosed / LSPatch / Geto / MMRL skeletons + plan
- `docs/specs` live upstream in [droidcommand-AI](https://github.com/Victorious93/droidcommand-AI)
  (`STATUS_TRAY.md`, `UNIFIED_BACKUP.md`)

## Privacy

`INTERNET` is declared for GitHub home-screen widgets (`https://api.github.com`),
for Update VictorLaunch (the public fleet feed on `https://victorious93.github.io`, and the VictorLaunch APK from `github.com` release pages only when you tap Download and install)
and for URL Tools (`https://www.virustotal.com` / `https://is.gd` on an explicit
tap, plus the user-supplied URL's hosts when you tap Expand). There is no
telemetry. Status and backup refuse secret-like fields. The GitHub token and
any VirusTotal API key are stored in EncryptedSharedPreferences and are never
part of `config.export`. VictorLaunch never holds the fleet backup wrapping key.

Notification badges use an opt-in `NotificationListenerService` (no extra
`uses-permission`). They stay off until you flip the in-app toggle and grant
notification access in system Settings. Preview text stays in memory only —
it is never logged and never included in `config.export`.

## Security checks

`.github/workflows/security-scan.yml` scans for committed secrets (gitleaks, full git history) and known-vulnerable dependencies (osv-scanner, plus direct Gradle dependencies) on every pull request, on pushes to `main` and weekly. It is report-only: findings show as warnings and in the run summary, with secret values redacted, and never block a merge.


### Fleet Guide note: Island firewall

Island screen → **Island firewall** → tick Island apps → **Turn on**, then allow the VPN when Android asks. **Turn off** stops it. Only Island apps are affected. Not yet run on a phone.

### Fleet Guide planning note

The [Network Monitor roadmap](ROADMAP.md#network-monitor-and-optional-victorsignal-integration) keeps basic monitoring standalone. Optional VictorSignal summaries and shortcuts are planned. This entry changes no launcher behavior.

### Fleet Guide — VictorLaunch Music

Swipe right from the first Home page and tap **Music** on Widgets. **Choose audio** opens Android’s file picker.
**VictorFiles** opens the file manager, where you can select songs and use **Share / export → VictorLaunch Music**.
Review up to 200 tracks per selection. **Play selection** replaces the queue and starts playback. **Add to queue** keeps the current tracks.
You can seek, shuffle, repeat, jump to a song or remove it. Closing the screen leaves playback running with media controls.
The queue belongs to the running playback service. Choose files again after the session ends. No broad storage permission is required.

### Fleet Guide — Music controls on Home

When Music has a queue, the main Home page shows a mini player. Tap the title for the full player or use previous, play/pause and next. Clear the queue to hide it.
With the DroidCommand assistant add-on enabled, a verified DroidCommand AI build can request play, pause, next or previous for the current queue. The private playback service stays internal. No file, title or playlist goes to the assistant.

### Fleet Guide — Music library

In Widgets → Music, use **Choose audio** for individual files or **Scan folder** for up to 200 audio tracks directly inside a selected folder. Subfolders are separate. Review the selection, then play it or add it to the queue.
Tap a heart to toggle Favorites or **Save queue** to create a named playlist. Open **Library** to review saved tracks before playing. Embedded artwork appears when the player supplies it.
Saving retains read access to the chosen files or folder. Temporary shares from VictorFiles can play immediately. If access cannot be retained, reselect those songs with the Android picker. Removing a playlist leaves the original audio alone.
