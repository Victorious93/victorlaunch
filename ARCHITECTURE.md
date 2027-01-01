# Architecture — VictorLaunch

Victorious Framework · written 2026-12-12 from the code at 4326053, refreshed 2026-12-22 at 22811a7 and 2026-12-23 at 2e350f7. Labels: [Certain] read in the code, [Likely] strong inference, [Guessing] assumption.

## 1. Modules

| Module | Sources | Tests | Role |
|---|---|---|---|
| `:app` | 108 | 6 | Activities, services, widgets, receivers, providers, Compose UI |
| `:core` | 94 | 84 | Pure Kotlin: protocol, bridge, launcher model, URL tools, GitHub, backup, fleet manifest, network, Shizuku and mods commands |
| `:shizuku-embed` | 3 | 0 | Embedded Shizuku client pieces |
| `:mods-embed` | 1 | 0 | Mods catalog glue |

[Certain] counts from `find` on `src/main` and `src/test`, refreshed 2026-12-23 at 2e350f7. The `:app` test classes: Robolectric `ExportedSurfacesTest` (bridge and theme provider refuse strangers), `HomeEditStorageTest`, `IslandCommandGuardTest`, `WidgetRefreshGuardTest` (refresh receivers stay private), `SafeExtrasTest` (unreadable Bundles), and plain JUnit `AppCellSpeechTest` (TalkBack strings).

## 2. `:app` packages

`launcher/` (18: `HomeActivity`, workspace pages, dock, drawer, folders, widgets host, gestures, scroll effects) · `island/` (6: work profile, admin receiver, commands) · `github/` (6) · `fleet/` (6: dashboard, install and update from the live feed or a local manifest) · `search/` (5: shortcuts, settings pages, contacts, ranking) · `url/` (5) · `bridge/` (4) · `dev/` (4: wireless debugging, toggles, logcat) · `network/` (4) · `settings/` (4) · `theme/` (4: gallery, `FleetThemeProvider`) · `audio/` (3: headset) · `share/` (3) · `widgets/` (3) · `command/`, `device/`, `mods/`, `notify/`, `shizuku/` (2 each) · `glance/`, `help/`, `inspect/`, `lockdown/`, `prefs/`, `security/`, `status/` (1 each). Added since: `backup/` (`AutoBackupStore`), `perapp/` (per-app settings applied before a launch), `setup/`, `ui/`. [Certain] folder names from `ls` at 2e350f7; the per-package counts above are from 2026-12-22.

## Feedback round (2026-12-24, #163–#177)

[Certain] From the owner's first phone feedback. `FleetPlanner` and the dashboard drop `AppClassifier.STANDALONE` apps; `FleetOutsideFeed` lists installed known fleet apps (VictorBots `com.victorious.bots`, ShizukuV `com.victorious.shizukuv`, Browser) that the feed lacks. Mods: `XposedScanner` reads metadata per app when the bulk query throws, `ModsScanLabel` / `ModsSummary` build the pills, Vector's manager is `org.matrix.vector.manager`, and each `ModsToolSpec` carries `about`, `goodFor` and `needs` from the projects' READMEs. `core/mods/MyModules` backs the My modules screen. Network Monitor no longer sends the protected `AIRPLANE_MODE` broadcast (`NetworkCommands.airplaneOutcome`) and has a home widget (`NetworkWidgetCopy`). Home: `GestureMap.showDockDrawerButton` hides the dock's drawer button once apps are pinned, `PageOverview.pagerLabel` and a Back to home button fix the Fleet page, `AppStores` picks a store for the search bar (`HomeLayoutConfig.homeSearchBar`, on by default), and `PinIds` makes Island pins resolve (`package@work<serial>`; personal pins stay plain package names). Widgets draw a rounded `widget_bg` tinted by `WidgetChrome`.

[Certain] Unit-tested in `:core` where pure; the Compose and Android wiring is compiled by CI only, and none of it has been tried on a phone by this session. Swiping back from the Fleet page was reported as broken; no cause was found in the code.

## 3. Surfaces that reach outside the app

[Certain] from `app/src/main/AndroidManifest.xml`:
- `HomeActivity`: exported HOME launcher.
- `bridge.BridgeService`: exported Messenger (`com.victorious.launch.action.BRIDGE`), the `EXTERNAL_NODE` link to droidcommand-AI. Authorizes by `Message.sendingUid`, package and signing certificate. Live traffic with a running controller is unverified (`docs/external-node.md`).
- `island.IslandActionActivity`: exported so the cross-profile intent filter can reach VictorLaunch's copy in the work profile, but guarded by the signature permission `ISLAND_COMMAND`, so only VictorLaunch itself can send clone, freeze, hide, offline or wipe commands (added 2026-12-22; before that any app could).
- `theme.FleetThemeProvider`: exported with no read permission so differently signed fleet apps can query; `query` checks the calling package and certificate. Writes need `READ_FLEET_THEME` and insert, update and delete are not offered.
- `island.IslandAdminReceiver`: device admin (`BIND_DEVICE_ADMIN`) for the work profile.
- Shizuku `ShizukuProvider`, about ten exported app widgets, `GitHubWidgetConfigureActivity`.
- `network.NetworkTileService` (2026-12-24): Quick Settings tile, exported but bindable only by the system (`BIND_QUICK_SETTINGS_TILE`). A tap turns Network Monitor off, turns it on only when phone and location access are already granted, or opens Network Monitor (`core/network/NetworkTile`).
- Permissions of note: `QUERY_ALL_PACKAGES`, `REQUEST_INSTALL_PACKAGES`, `REQUEST_DELETE_PACKAGES`, `READ_PHONE_STATE`, location, biometrics, Termux `RUN_COMMAND`. `WRITE_SECURE_SETTINGS` is granted out of band (adb, Shizuku or root).
- Outbound network: `api.github.com` (widgets), VirusTotal (own key, on tap), is.gd, redirect expansion, the fleet feed on `victorious93.github.io` and release APKs from `github.com/Victorious93` (Install / Update, on open and on tap), and icons of fleet apps that aren't installed from `raw.githubusercontent.com/Victorious93/<repo>/<release tag>/`, then the repo's fastlane store icon at `HEAD` (Install / Update only, no redirects, PNG/WebP only, cached; `core/fleet/FleetIcons`, 2026-12-24).
- Files the user picks: a fleet APK is installed only if its SHA-256 matches the feed, its signer matches the pin and its package is the row's app; the installer session is also told the package (`FleetPlanner.packageMatchesRow`, 2026-12-22). A launcher backup is read through `ConfigBackupCodec.decodeWithNotes`, which drops home items outside pages 0..31, cells 0..11 or spans 1..6, skips damaged entries and lists them in the import preview (2026-12-22).
- Backup contents (2026-12-23): besides dock, workspace, lists and grid, a backup carries drawer tabs, per-app icon and name edits and icon swipe actions (#119, #120). These three are nullable on `LauncherPreferences`: only `AppSettings.backupPreferences()` (Settings export and import) loads them, so the bridge and other readers of `launcherPreferences()` never overwrite them, and a file without them leaves the phone's copy alone. Per-app entries are arrays with the package as a value, because `ConfigBackupCodec.scan` checks field names (and token-shaped values) for secrets rather than every word (#116).

## 4. Release path

[Certain] Every push to `main` builds a debug-signed APK and replaces the `debug-latest` pre-release. A second job packages the root module zip and checks its layout. There is no release-signed build.

## 5. Known gaps

1. **[Certain] Most of `:app` has no JVM tests.** Robolectric covers the exported bridge, theme provider, Island guard, widget refresh receivers and Bundle reading; screens, services and widgets run only on devices.
2. **[Certain] No Quickstep recents or Lawnchair preference overlay**; the full Lawnchair tree is not imported (`docs/LAWNCHAIR_REBASE.md`).
3. **[Certain] Bridge traffic against a live controller is unverified** (`docs/external-node.md`), including the new `fleet.actions.list` and `fleet.action.open`.
4. **[Likely]** Merging to `main` doubles as a public pre-release, so a broken merge ships at once.

## Headset (2026-12-17)

[Certain] `audio/HeadsetWatcher` (app) registers an `AudioDeviceCallback` while `HomeActivity` exists, maps device types to `core/launcher/HeadsetPort` and emits `HEADSET_CONNECTED` / `HEADSET_DISCONNECTED` through the pure, unit-tested `HeadsetLogic`. The triggers are `HomeGesture` entries outside `GestureMap.ASSIGNABLE`, stored with the other bindings, and run through the same `runBinding` in `HomeScreen`; `GestureMap.needsHomeInFront` skips home-only actions when another app is in front.

[Certain] Drawer voice search: `audio/VoiceSearch` runs `SpeechRecognizer` after a tap, routes capture with `setCommunicationDevice` (API 31+, choice from `HeadsetLogic.pickMicRoute`) or Bluetooth SCO, and releases the route when done. The pure `core/launcher/VoiceQueryParser` (unit-tested) turns the phrase into search text: "open X" also launches the top fuzzy match through the normal `onLaunch` path, and "command X" becomes `>X` so the palette offers it without running anything. New permissions: `RECORD_AUDIO` (runtime, optional) and `MODIFY_AUDIO_SETTINGS` (normal), both listed in `scripts/root-module/reviewed-permissions.txt`.

[Certain] Headset buttons: `audio/HeadsetButtonService` is a second opt-in accessibility service with `flagRequestFilterKeyEvents` and no window content. It feeds `KEYCODE_HEADSETHOOK` / `KEYCODE_MEDIA_PLAY_PAUSE` down/up times to the pure `core/launcher/HeadsetPressCounter` (unit-tested) and always returns false, so the key still reaches the media app. Double, triple and long press are `HomeGesture` headset triggers that run through the same handler as connect/disconnect. [Guessing] whether a given phone delivers the headset key to accessibility at all; settings shows the last press seen so it can be checked.

## Home editing (2026-12-22)

[Certain] `HomeLayoutConfig.layoutLocked` (Settings → Dock & icons) makes `refuseIfLayoutLocked` in `LawnchairHome.kt` refuse every edit path on home and in the dock, and from the drawer. `LawnchairHome` keeps an `editRev` counter that it reads with the workspace and bumps after its own edits, because settings writes are not observable. Folder rename (`WorkspacePages.renameFolder`) and Undo after Remove (`WorkspacePages.restoreItem`, apps and folders only, 6 s) are in `:core` with tests. "Add new apps to home" runs `NewAppPlacement` on the home screen's 15-second refresh, with a watermark of the newest handled install time. The drawer's New chip uses `DrawerModel.recentlyInstalled` on `LauncherActivityInfo.getFirstInstallTime`.

[Certain] Folders and dock (PRs #101–#105): `WorkspacePages.removeFromFolder` takes one app out of a folder (a one-app folder turns back into that app's icon in place, an empty one is removed); `WorkspacePages.addToFolder` is wired from each app's drawer menu (Add to *folder*, locked folders left out, up to 6), and New folder makes a one-app folder named by `nextFolderTitle`. Dock edits go through `core/launcher/DockEdit`: `remove`, `move` (steps over stored entries the dock doesn't show) and `pin` (a full dock drops hidden or uninstalled entries first, then the oldest shown app, which the drawer names in a toast). `DockRow` re-reads settings when `editRev` changes. All of these are refused while the layout is locked.

[Certain] Rearranging and search (PRs #107–#111): `core/launcher/HomeMoves` gives home apps and folders Move left / right (swap with the neighbour on the same page in list order) and Move to previous / next page (first free cell there, last in that page's list order); a folder keyed by its cell keeps that key as its `folderId`, so `FolderLock` and `SwipeFolders` keys survive the move. Widgets move the same way since the widget edit PR; `core/launcher/WidgetEdit` adds resize (spans capped by the page's columns and rows, 6 rows at most) and drop-to-move (`moveTo`: same page, after a later item or before an earlier one). `core/launcher/WidgetStyle` holds a widget's look (font, bold, text size, title and text colours, card colour and opacity), saved per AppWidget id by `prefs/WidgetStyleStore`; `widgets/WidgetStyler` applies it to VictorLaunch's own RemoteViews (fonts as `TypefaceSpan`), and `launcher/WidgetSlot` draws a card behind other apps' widgets. Other apps' text can't be restyled from a launcher. A home icon's menu also offers Move to *folder* (`WorkspacePages.addToFolder`). Dock removal gets the same 6 s Undo as home, via `DockEdit.restore`, which never pushes another app out of a full dock. `AppSearch.score` folds accents (`AppSearch.fold`, NFD minus combining marks) and splits words at inner capitals; contact, shortcut and settings search reuse it.

[Certain] Later edits (#113–#115): `WorkspacePages.moveInFolder` reorders a folder's apps (the first four are its preview), `DrawerModel.moveTab` / `renameTab` edit your own drawer tabs (Delete asks first), and dock icons take the same per-app swipe-up action as home icons.

## Home look, gestures and privacy (2026-12-23, #123–#152)

[Certain] `core/launcher/HomeLayoutConfig` holds the home look as one `key=value;…` pref (`home_layout`), decoded leniently and clamped. Fields added this round, all off or unchanged by default: `infiniteScroll` (`InfiniteScroll.nextPage`), `drawerFastScroll` / `drawerRememberPosition` / `drawerCloseAfterLaunch` (`DrawerIndex`, A–Z bar), `hideStatusBar` / `darkStatusIcons` (applied by `HomeActivity.applyStatusBar` through `WindowInsetsControllerCompat`, re-run by a preference listener on `AppSettings.LOOK_KEYS`), `wallpaperScroll` (`WallpaperScroll` offsets fed to `WallpaperManager.setWallpaperOffsets` from the pager), `openAnimation` (`AppCatalog.launch` passes `ActivityOptions.makeCustomAnimation` with `res/anim` resources; System passes null), and `folderStyle` / `folderShape` (`FolderPreviews.slots` lays out a folder's first four icons in a square box). Backups carry the whole string as `homeLook`; a file never changes `layoutLocked` (#123). The dark-theme schedule is `core/theme/ThemeSchedule`, applied by `FleetThemeResolver`, with `HomeActivity` checking every 30 s.

[Certain] Gestures: `GestureMap` now offers Home button (`HomeGesture.HOME_BUTTON`, decided by `HomeButton` from `HomeActivity.onNewIntent`), Recent apps (`GLOBAL_ACTION_RECENTS` through the opt-in "VictorLaunch gesture actions" accessibility service), fleet shortcuts (`FleetShortcuts`: VictorSuite terminal, DroidCommand toolbox and chat, opened through their public intents), Go to the main page, Expand quick settings, Show or hide the dock, and Jump to a page. Actions that act on home run in `LawnchairHome.runLocal`; the rest go to `HomeScreen.runBinding`. `GestureMap.TARGETED` lists the actions that keep a target after a colon: the package for Launch app and the pager page (0–20) for Jump to a page, which `pageOf` validates and the backup check reuses. `IconSwipes.ACTIONS` leaves Jump to a page out.

[Certain] Backups: gestures and your search shortcuts travel in backups (#123); shortcuts whose link holds a key or token are left out. `core/backup/AutoBackups` names, keeps (5) and dates automatic copies, and `backup/AutoBackupStore` writes them to `filesDir/auto-backups`: a daily one on resume, and one before every import or restore. Settings can restore one through the same dry-run preview as a file.

[Certain] Privacy: the drawer menu locks or unlocks an app (biometrics or PIN first) and clones it to Island with the existing signature-guarded `IslandActionActivity` command (#135). Guest mode (`core/guest/GuestMode`, `launcher/GuestHome`) is a launcher-level screen of chosen apps that needs a screen lock to start and biometrics to leave; it is not an Android guest user, which a launcher can't create (#145).

[Certain] Bridge: `fleet.actions.list` (read, #146) lists the public actions installed fleet apps offer in their long-press menus, minus locked apps, without intent data or shortcut ids. `fleet.action.open` (action, #150) opens one of them only after Allow on the phone for every caller, the pinned controller included: it is not in `RemoteActionPolicy.FULL_CONTROL_OPS`, and the dispatcher parks it through the existing `NeedsConfirm` → `ConfirmActivity` path with a `PendingConfirm.summary` naming the action. It looks the action up again before the prompt and again after Allow. Mesh and router VPN switches are refused (`FleetVpnToggles.isToggle`), so the earlier rule that the bridge never toggles a VPN still holds. The op avoids `run` in its name because `CommandPaletteTest` bans exec-like op names.

[Likely] Other sessions' work in the same days, not reviewed here in depth: the Settings hub and its search catalog (`core/settings/SettingsCatalog`), automatic drawer categories from Android's per-app category (#137), and per-app settings applied before a launch (`perapp/PerAppRunner`, restored on return home).

[Certain] Everything in this section is unit-tested in `:core` where it is pure; the Compose and Android wiring is compiled by CI only, and none of it has been tried on a phone by this session.


## Fleet apps working together (2026-12-24)

One owner per feature. `core/fleet/FleetCapabilities` lists each feature that a fleet app and
VictorLaunch both have, the fleet app that owns it, what VictorLaunch hands over, and what it
does on its own. An owner takes over only when it is installed **and**, for a handoff that
passes the user's words (the assistant question, a web search), its signing cert matches
`FleetInstallPins` or one of the user's own pins for that same package. A handoff that only
opens the app's own screen or shortcut needs the package to be installed. The Fleet page's
"Working together" card shows the table live.

| Feature | Owner | Handoff | Needs a pin |
|---|---|---|---|
| Assistant | DroidCommand | Ask DroidCommand (COMPANION_ASSIST, consent in DroidCommand) | Yes |
| Web search | Victorious Browser | "Search the web" opens there | Yes (no release pin yet) |
| PC keyboard & mouse | Victorious Keyboard | widget opens its pairing screen | No |
| Mesh VPN | Victorious Mesh | its published on/off shortcuts | No |
| Router controls | Victorious Mesh (router VPN on/off from its router dashboard, or `com.victorious.fleet.action.ROUTER_CONTROL`), else VictorMango | the VPN tile's menu shows the owner's Router VPN on/off, and Open router controls when declared | Yes |
| Root modules | VictorRoot | My modules → Manage in VictorRoot | No |

No new permission. `com.victorious.victorroot` was added to `<queries>`.

Router control is a contract, not one app: any pinned fleet app with an exported activity for `com.victorious.fleet.action.ROUTER_CONTROL` can own it, Victorious Mesh first. That is the hook for Mesh's planned OpenWrt router dashboard.

[Certain] Add-ons: `core/addons/AddOns.kt` (`AddOnCatalog`) lists each add-on, its widget providers and the fleet app it needs; `addons/AddOnRuntime.kt` saves the switch and enables or disables the add-on's providers with `setComponentEnabledSetting`. Recent apps and Root modules have no switch here and open Home gestures and Mods. The DroidCommand AI widget (`widgets/DroidCommandWidget.kt`) sends every ready tap to the non-exported `DroidCommandWidgetActivity`, which re-checks the ASSISTANT add-on and DroidCommand's pinned signature, then opens DroidCommand's `OPEN_CHAT` / `OPEN_TOOLBOX` / `OPEN_NOTES` / `OPEN_AUTOMATION` actions (the ones its own launcher shortcuts use) or shows `AskDroidCommandDialog`. No new permission.

[Certain] Fleet dashboard (owner's request, 2026-12-27): it is no longer pager page 0. `PageOverview.LEADING_PAGES` is 0, so the pager holds only home pages and swiping left from the first home page does nothing; the owner hasn't picked a new use for it yet. The dashboard opens full screen from the **Fleet apps** button above the dock (a Compose `Dialog` in `LawnchairWorkspace`). Saved Jump to a page targets still count home pages from 1; target 0 (the old Fleet page) opens the dashboard (`PageOverview.jumpPagerIndex`).

[Certain] Widget page (owner's pick, 2026-12-28: "A widget page", start empty): pager page 0 again (`PageOverview.LEADING_PAGES` = 1). `WidgetsPage` shows `AppSettings.widgetPage()` (per Space, `WidgetPageLayout`: ordered widget ids with a height in rows), stacked full width, apart from the home grid so page overview and moves are unchanged. Add cards come from `WidgetSuggestions.available` (provider installed, not already on the page; another app's provider only when signed with its pinned key where `FleetInstallPins` has one). Adding goes through the same `ACTION_APPWIDGET_BIND` flow as home (`pendingPageTarget`); `WidgetHostHolder.releaseOrphans` keeps every Space's widget-page ids. `SecurityWidget` reads `KeyguardManager.isDeviceSecure`, the work profile and the locked-apps list; no new permission.

[Likely] Home and widget redesign (owner OK'd the mockups, 2026-12-30): `HomeHeader` keeps the pills and four 44 dp buttons in one row (Network Monitor, Island, Settings, More; More is a `FitDropdownMenu` with Developer panel, Mods, My modules, Help). The row above the dock is `HomeChip`s (Space, Fleet, Edit home) and `PageDots`, whose semantics carry `PageOverview.pagerLabel`; Edit home holds Add widget and Pages. `WidgetsPage` has its own header with Home, names each widget over its view with a ⋮ menu, and lists suggestions as Settings-style rows (`IconBadge`). The DroidCommand widget picks `widget_droidcommand` (two rows), `widget_droidcommand_small` (one row; `RemoteViews(Map<SizeF, RemoteViews>)` on Android 12+, `OPTION_APPWIDGET_MAX_HEIGHT` before) or `widget_droidcommand_fix` from `DroidCommandWidgetCopy.state`; its card is kept at least 94% opaque. Get it and Turn on open `HomeActivity` with `LauncherIntents.FLEET` / `ADD_ONS`. No new permission.

[Certain] Fleet app integrations (owner said "All", 2026-12-31), public entry points only, no new permission or network: `SearchExtra.AskBot` hands the drawer query to VictorBots' exported `ShareActivity` (`ACTION_SEND` text/plain, `search/VictorBotsAsk`); VictorBots has no release pin, so the row needs only that exact exported screen. `WidgetSuggestions` adds VictorBots' `AskWidget` and DroidCommand's `widget.StatusWidgetProvider`. `FleetPublicActions` gives VictorSMS **Open dialer** (`ACTION_DIAL`, no data). What these apps don't offer yet: a VictorSMS Teach Mode entry point (needs a VictorSMS change), and VictorLinux Night School or PC status in the launcher without Victorious Browser (the PC pairing lives there; a direct link would need network access in VictorLaunch).
