# CLAUDE.md — VictorLaunch

Victorious Framework fleet app. Read this first, then [ARCHITECTURE.md](ARCHITECTURE.md) and [ROADMAP.md](ROADMAP.md). Next build item: ROADMAP L2 (needs a phone with droidcommand-AI). The Hardening table and Next round N1 to N5 were merged on 2026-12-22 and wait for a phone check; the order and pass marks are in `docs/TESTING.md`.

## What it is

A Launcher3-style home-screen launcher in Kotlin and Compose (`com.victorious.launch`, minSdk 26, target 35, GPLv3). It is the fleet hub: status tray, fleet dashboard, fleet long-press actions and share targets light up only for fleet apps that are installed. It works standalone. Lawnchair is the intended base but is not vendored (`docs/LAWNCHAIR_REBASE.md`).

## Build and test

```bash
./gradlew :core:test           # pure-logic unit tests
./gradlew :app:testDebugUnitTest # Robolectric tests for the exported bridge and theme provider
./gradlew assembleDebug     # needs the debug keystore, see below
```

- Modules: `:app` (Android UI and services; Robolectric tests cover the exported surfaces), `:core` (pure Kotlin logic, tested), `:shizuku-embed`, `:mods-embed`.
- CI (`.github/workflows/android.yml`) runs `:core:test` and `:app:testDebugUnitTest`, decodes the debug keystore from secrets, builds the app and the device-test APK, runs the emulator device tests (`docs/DEVICE_TESTS.md`: UI smoke tests, idle soak locked with a PIN, monkey), and republishes the `debug-latest` pre-release on every push to `main` once those pass. A merge to `main` therefore publishes an APK if the device tests pass.
- Device tests: `app/src/androidTest` (UiAutomator, StrictMode in the test process only) and `scripts/emulator/`. Add a UI test there when you add a screen.
- The debug keystore is not in the repo (`keystore/README.md`). Never commit a keystore or its passwords.
- The `module/` and `scripts/root-module/` tree builds an optional Magisk / KernelSU / APatch module (`docs/ROOT_MODULE.md`); CI shellchecks it.

## Where things live

- `app/src/main/kotlin/com/victorious/launch/<feature>/` for UI, services, widgets and receivers.
- `core/src/main/kotlin/com/victorious/launch/core/<feature>/` for logic that `:app` calls; put new logic here so it can be unit-tested.
- First-run setup guide: rules in `core/.../setup/SetupGuide.kt`, Android checks and screens in `app/.../setup/`. When a new feature needs an Android setting, add a step there.
- `docs/MANUAL.md` is the user manual; `docs/external-node.md` is the bridge contract; `docs/specs/FLEET_THEME.md` is the theme provider contract.

## Rules for working here

- Keep fleet features optional: if a fleet app is missing, show "no data" or hide the feature.
- Every privileged action (Shizuku, root, Termux `RUN_COMMAND`, `WRITE_SECURE_SETTINGS`) is an explicit tap, with a confirm step for destructive commands. Root is opt-in.
- Exported components authorize by package plus signing certificate (`security/SigningCerts.kt`), not by a signature permission. Keep it that way for the bridge and the theme provider.
- Secrets (GitHub token, VirusTotal key) stay in encrypted preferences and are never exported or written by a backup.
- Keep docs true to the code and label claims [Certain], [Likely] or [Guessing].
- Open draft PRs. Remember that merging publishes `debug-latest`.

---
Victorious Framework · written 2026-12-12 from the code at 4326053

## Standing documentation rule

Whenever you add a feature, add new code, or merge a PR that changes behavior in this repo, you MUST:

1. Update this repo's README to mirror the change, so a reader knows what the project does now.
2. Record the change for the Fleet Guide handbook (the offline fleet to-do manual maintained by the Fleet Guide bot), so the handbook stays current.

Shared fleet standard: [victorious-fleet CLAUDE.md](https://github.com/Victorious93/victorious-fleet/blob/main/CLAUDE.md) and [fleet-manifest ROADMAP.md](https://github.com/Victorious93/fleet-manifest/blob/main/ROADMAP.md).
