# Architecture — VictorLaunch

Victorious Framework · written 2026-12-12 from the code at 4326053. Labels: [Certain] read in the code, [Likely] strong inference, [Guessing] assumption.

## 1. Modules

| Module | Sources | Tests | Role |
|---|---|---|---|
| `:app` | 80 | 3 (Robolectric, since 2026-12-22) | Activities, services, widgets, receivers, providers, Compose UI |
| `:core` | 49 | 29 | Pure Kotlin: protocol, bridge, launcher model, URL tools, GitHub, backup, fleet manifest, network, Shizuku and mods commands |
| `:shizuku-embed` | 3 | 0 | Embedded Shizuku client pieces |
| `:mods-embed` | 1 | 0 | Mods catalog glue |

[Certain] counts from `find` on `src/main` and `src/test`.

## 2. `:app` packages

`launcher/` (13: `HomeActivity`, workspace pages, dock, drawer, folders, widgets host, gestures) · `island/` (6: work profile, admin receiver, commands) · `github/` (6) · `fleet/` (5: dashboard, install and update from a local manifest) · `url/` (5) · `bridge/` (4) · `dev/` (4: wireless debugging, toggles, logcat) · `network/` (4) · `settings/` (4) · `theme/` (4: gallery, `FleetThemeProvider`) · `share/` (3) · `widgets/` (3) · `command/`, `device/`, `mods/`, `notify/`, `shizuku/` (2 each) · `help/`, `inspect/`, `lockdown/`, `prefs/`, `security/`, `status/` (1 each).

## 3. Surfaces that reach outside the app

[Certain] from `app/src/main/AndroidManifest.xml`:
- `HomeActivity`: exported HOME launcher.
- `bridge.BridgeService`: exported Messenger (`com.victorious.launch.action.BRIDGE`), the `EXTERNAL_NODE` link to droidcommand-AI. Authorizes by `Message.sendingUid`, package and signing certificate. Live traffic with a running controller is unverified (`docs/external-node.md`).
- `theme.FleetThemeProvider`: exported with no read permission so differently signed fleet apps can query; `query` checks the calling package and certificate. Writes need `READ_FLEET_THEME` and insert, update and delete are not offered.
- `island.IslandAdminReceiver`: device admin (`BIND_DEVICE_ADMIN`) for the work profile.
- Shizuku `ShizukuProvider`, about ten exported app widgets, `GitHubWidgetConfigureActivity`.
- Permissions of note: `QUERY_ALL_PACKAGES`, `REQUEST_INSTALL_PACKAGES`, `REQUEST_DELETE_PACKAGES`, `READ_PHONE_STATE`, location, biometrics, Termux `RUN_COMMAND`. `WRITE_SECURE_SETTINGS` is granted out of band (adb, Shizuku or root).
- Outbound network: `api.github.com` (widgets), VirusTotal (own key, on tap), is.gd, redirect expansion.

## 4. Release path

[Certain] Every push to `main` builds a debug-signed APK and replaces the `debug-latest` pre-release. A second job packages the root module zip and checks its layout. There is no release-signed build.

## 5. Known gaps

1. **[Certain] `:app` tests cover only the exported-surface auth** (L1, 2026-12-22). The Island commands still run only on devices.
2. **[Certain] No Quickstep recents or Lawnchair preference overlay**; the full Lawnchair tree is not imported (`docs/LAWNCHAIR_REBASE.md`).
3. **[Certain] Bridge traffic against a live controller is unverified** (`docs/external-node.md`).
4. **[Certain]** `docs/MANUAL.md` line 473 marks Hide / Lock toggles as a placeholder.
5. **[Likely]** Merging to `main` doubles as a public pre-release, so a broken merge ships at once.

## Headset (2026-12-17)

[Certain] `audio/HeadsetWatcher` (app) registers an `AudioDeviceCallback` while `HomeActivity` exists, maps device types to `core/launcher/HeadsetPort` and emits `HEADSET_CONNECTED` / `HEADSET_DISCONNECTED` through the pure, unit-tested `HeadsetLogic`. The triggers are `HomeGesture` entries outside `GestureMap.ASSIGNABLE`, stored with the other bindings, and run through the same `runBinding` in `HomeScreen`; `GestureMap.needsHomeInFront` skips home-only actions when another app is in front.

[Certain] Drawer voice search: `audio/VoiceSearch` runs `SpeechRecognizer` after a tap, routes capture with `setCommunicationDevice` (API 31+, choice from `HeadsetLogic.pickMicRoute`) or Bluetooth SCO, and releases the route when done. The pure `core/launcher/VoiceQueryParser` (unit-tested) turns the phrase into search text: "open X" also launches the top fuzzy match through the normal `onLaunch` path, and "command X" becomes `>X` so the palette offers it without running anything. New permissions: `RECORD_AUDIO` (runtime, optional) and `MODIFY_AUDIO_SETTINGS` (normal), both listed in `scripts/root-module/reviewed-permissions.txt`.

[Certain] Headset buttons: `audio/HeadsetButtonService` is a second opt-in accessibility service with `flagRequestFilterKeyEvents` and no window content. It feeds `KEYCODE_HEADSETHOOK` / `KEYCODE_MEDIA_PLAY_PAUSE` down/up times to the pure `core/launcher/HeadsetPressCounter` (unit-tested) and always returns false, so the key still reaches the media app. Double, triple and long press are `HomeGesture` headset triggers that run through the same handler as connect/disconnect. [Guessing] whether a given phone delivers the headset key to accessibility at all; settings shows the last press seen so it can be checked.

## Exported-surface tests (2026-12-22, L1)

[Certain] `security/ExportedCallerGate` holds the caller checks: `bridgeCaller` (uid to packages, certificates, paired, pinned) for `BridgeService` and `requireThemeReader` for `FleetThemeProvider`. Both components call it, so the code under test is the code that runs. `app/src/test` uses Robolectric with a plain `Application` (not `VictorLaunchApp`, whose `onCreate` starts Shizuku and WorkManager), fake packages installed through `ShadowPackageManager`, and the real `AppSettings` for pairing and pins. Runs on SDK 27 (`GET_SIGNATURES`) and 34 (`GET_SIGNING_CERTIFICATES`). [Certain] Not covered: the Binder plumbing that supplies `Message.sendingUid` and `callingPackage`; that still needs a device (L2).
