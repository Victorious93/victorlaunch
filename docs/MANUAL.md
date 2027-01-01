# VictorLaunch manual

This is the user manual for VictorLaunch, the home-screen launcher for the Victorious fleet. The same text is shown in **Settings → Help** on the phone.

Screenshot files named below are placeholders. Drop real captures into `docs/screenshots/` using those file names when you photograph a device.

---

## What VictorLaunch is

VictorLaunch is the **fleet hub on the home screen**. It is the first thing you see after unlock: a workspace, a dock, an app drawer, and a **status tray** across the top.

It is not the controller. **DroidCommand AI** (`ai.droidcommand.app`) is the controller. VictorLaunch:

- launches apps (personal profile and the Island work profile)
- shows live fleet health **only** as the controller published it
- can ask the controller to export or import a fleet backup, but **never holds the wrapping key**
- can be a profile owner of a managed work profile (“Island”)
- speaks the fleet EXTERNAL_NODE bridge so other paired apps can ask it questions

VictorLaunch does **not** scrape Mesh, VPN, Browser, or VictorSMS itself. If the controller is missing, unpaired, or silent, the tray shows “no data”. It does not invent green lights.

---

## Role as the fleet hub

Think of three layers:

1. **Home screen** — you. Icons, dock, Island tab, lockdown.
2. **Controller** — DroidCommand AI. Pairing table, aggregated `node.status.get`, fleet backup envelope.
3. **Other nodes** — Mesh, Browser, VictorSMS, and the rest. They answer the controller. VictorLaunch reads the controller’s picture.

VictorLaunch also answers `node.status.get` for **itself** (`node_health`), so the controller can include this launcher in that picture.

---

## Setup

### 1. Install the debug build

CI and matching local debug builds sign with a **gitignored** debug keystore. CI decodes it from GitHub secrets (`VL_DEBUG_KEYSTORE_B64` and the password secrets). Locally, put `keystore/victorlaunch-debug.jks` and export `VL_DEBUG_*`. If the file is missing, Gradle falls back to the default Android debug key and warns — that APK will not match the published cert. The current debug certificate SHA-256 is in `keystore/README.md`. The old committed cert `1B:06:A8:…:BA:CA` is **REVOKED**. History is not rewritten. Release builds are signed only from environment secrets; there is no release key in this tree.

Install the APK, then open VictorLaunch.

### Setup guide (first launch)

On a new install VictorLaunch opens a **setup guide** before the home screen. It is one page per Android setting it uses, and each page has a button that opens the right screen. When you come back, the step shows **✓ Done** if the phone now has it.

| Step | What it unlocks | Button opens |
|---|---|---|
| Make VictorLaunch your Home app | Home screen, dock, status tray | Android's Home app picker |
| Notification dots | Dots and previews on icons | Notification access (turns the dots switch on too) |
| Usage access | Running apps on the Fleet page | Usage access (or **Allow it with Shizuku** when Shizuku is ready) |
| Install fleet apps | Install / Update from the fleet feed | Install unknown apps → VictorLaunch |
| Hide and Lock | Lock asks for your fingerprint or PIN | Screen lock setup, and Settings → Lockdown to pick apps |
| Connect DroidCommand AI | Status tray, remote panels | Install / Update, or **Trust this DroidCommand AI** when it's installed with an unpinned key |
| Island (work profile) | Second copies of apps you can pause | Work profile setup (or **Create it with Shizuku**) |
| Shizuku | Freeze, hide, force-stop, Island commands on a profile VictorLaunch doesn't own | The same confirm as Settings, then the Shizuku app |
| Lock gesture and headset buttons | Double-tap to lock, headset button actions | Accessibility |

- **Skip:** every step has **Skip this step**, and the first page has **Skip setup**. **Later** closes the guide; it opens again the next time VictorLaunch starts until you finish or skip it.
- **Come back:** **Settings → Setup guide → Open setup guide** brings it back at any time.
- **Already have a work profile?** If another app made it (Island, Insular, Shelter or a work account), the Island step says VictorLaunch uses it as its Island: its apps list and Pause and Resume work, and Clone, Freeze and Hide need Shizuku. [Likely] VictorLaunch tells its own profile from another app's by whether a copy of VictorLaunch is in it; Android doesn't tell the personal side who owns the profile.
- **When it opens by itself:** [Certain] on a fresh install, and on an update where VictorLaunch isn't the Home app yet. An update on a phone already using VictorLaunch as Home doesn't open it. Once you finish or skip, it never opens by itself again.
- **Without a screen lock**, [Certain] **Lock** can't ask for anything, so locked apps open with no check. The Hide and Lock step is there to catch that.
- Microphone, contacts and calendar aren't in the guide: Android asks for them when you turn on the feature that uses them.

![Home after first launch](screenshots/01-home.png)
*Placeholder: empty workspace, status tray with “no data”, dock with the app-drawer button.*

### 2. Make it the default launcher

1. Open **Settings** (gear on the home screen) → **Default launcher**.
2. Tap **Open default-home settings**.
3. Choose **VictorLaunch**.

Android may also ask the first time you press Home.

![Default home picker](screenshots/02-default-home.png)
*Placeholder: Android’s “Choose a home app” sheet with VictorLaunch selected.*

### 3. Create the Island work profile (optional)

Island is a **managed work profile**. VictorLaunch is the **profile owner** of that profile.

1. Home → the briefcase **Island** button, Settings → **Open Island screen**, or the app drawer → **Island** → **Create Island**.
2. Accept Android’s provisioning screens. This is a real managed profile, not a fake folder. VictorLaunch is the **profile owner**.
3. After provisioning, the Island tab lists apps in that profile via `LauncherApps`.
4. Long-press a personal app in the drawer and pick **Clone to Island** to add a copy to the work profile; the copy has its own data and accounts, and pausing Island pauses its notifications. The two copies don't share anything, and Island apps are still on the same phone, so this is separation, not a sandbox against a hostile app.
5. From the **Island screen** you can also **clone** a personal app into the profile, **freeze / unfreeze** work-profile apps, turn **offline / private** on, or **lockdown** (freeze all + pause). **Remove work profile** asks for an explicit confirm and never wipes without it.

To pause or resume the profile: **Pause Island** / **Resume Island** (Quiet mode).

**Offline / private** (non-root): public DevicePolicyManager user restrictions (`no_config_wifi`, `no_config_mobile_networks`, `no_config_vpn`, `no_sharing_into_profile`) plus Quiet mode. This does **not** drop packets. Root/Shizuku path: freeze work-profile packages and enable Quiet mode. Per-UID netpolicy reject is not a public API from this APK.

**Lockdown** freezes every Island app and pauses the profile. It does not wipe. Confirm is required.

**Wipe** deletes the Island user and every cloned app. VictorLaunch in the personal profile stays. Confirm is required. There is no silent `wipeData`.

**Inactivity wipe** (off by default; not tried on a phone yet): if the phone isn't unlocked for a set time (72 hours unless you choose 2 to 720), VictorLaunch erases Island. You turn it on, off or change the time from DroidCommand AI, and every change asks **Allow** on this phone first. It needs a screen lock. Warnings show on the lock screen 24 hours and 1 hour before. The time is counted even while the phone is off: if the deadline passed while it was off, Island is erased after the next unlock, because a late unlock doesn't count. Only Island is erased; your personal apps and VictorLaunch stay. While Island is paused it can't be erased, so the erase happens when Island is resumed. Details: `docs/INACTIVITY_WIPE.md`.

**Island's own lock** (off by default; not tried on a phone yet): on the Island screen, **Set Island's lock** opens Android's own screen for a work-profile lock, separate from your phone's lock, so opening Island apps asks for it. **Erase Island after wrong tries** (off, 5, 10, 15 or 20) asks you to confirm, then Android erases Island after that many wrong tries in a row at Island's lock; your personal apps and VictorLaunch stay. If Island shares the phone's lock, wrong tries at the phone's lock count instead. Island's copy of VictorLaunch shows a short message saying whether the limit was set, because it can't answer the personal side. [Guessing] An Island created before this version may refuse the limit until it is removed and created again, because Android may keep the older list of admin powers.

**Hide Island** (Settings → Island, off by default; not tried on a phone yet): pauses Island and hides its tab in the drawer, the Island button on the home screen, **Clone to Island**, and Island apps on the home screen, dock and search. Your pins are kept and come back when you show Island again. Showing it again asks for your fingerprint or face (or the screen lock). Settings → Island and the Island screen still show it, and so do Android's own Settings and its work-apps switch, which VictorLaunch can't hide. Safe-mode hiding isn't possible: in safe mode Android doesn't run VictorLaunch. If the dock is full while Island is hidden, pinning another app to the dock may push out a hidden Island pin.

**Island firewall** (optional; not tried on a phone yet): on the Island screen, **Island firewall** opens a screen inside Island. Tick the Island apps that shouldn't reach the internet and tap **Turn on**; Android asks you to allow the VPN the first time. Only the ticked apps go into Island's VPN, and what they send is dropped. Other Island apps and your personal apps aren't affected, and nothing is forwarded or logged. **Turn off** stops it. You can't tick nothing and turn it on, because Android would then route every Island app into the VPN. [Guessing] If another VPN app is already on inside Island, Android lets only one run there at a time.

**Island vault** (optional; not tried on a phone yet): on the Island screen, **Open Island vault** opens it inside Island. Choose a folder, for example on the SD card, then **Add a file**, or share a file from an Island app to **Save to Island vault** (it asks before saving). Each file is encrypted (AES-256-GCM, in 1 MB parts) with a key kept in Island's Android Keystore; its name is encrypted too. When Island is erased, the key goes with it, so the vault files stay on the SD card but nobody can open them. Limits: apps can't be made to save into the vault by themselves, so you add or share each file, and the original stays where the app saved it until you delete it. **Open** decrypts one file into VictorLaunch's cache in Island and hands it read-only to an Island app; the copy is removed when you open another or close the vault. [Guessing] Some phones don't offer the SD card to work-profile apps; then choose a folder in Island's own storage, which Island's erase removes too.

**Whole-phone wipe, rooted phones only** (off by default; not tried on a phone yet): turned on from DroidCommand AI, with **Allow** on this phone. It needs Dev panel → **Allow root**, and your root manager asks you to grant VictorLaunch when you turn it on. While it is on, a remote wipe from your VictorLinux coordinator factory-resets the whole phone, erasing everything on it, and if you chose it so does the inactivity timer. This can't be undone. If root fails, Island is erased instead. [Likely] It uses Android's own factory reset, which some makers' builds may ignore; then Island is erased 15 minutes later.

**Island app control from DroidCommand AI** (not tried on a phone yet): DroidCommand can list Island's apps, freeze, unfreeze, hide or unhide one, and grant, deny or reset one of its runtime permissions. Only apps inside Island; your personal apps can't be reached this way. Every change asks **Allow** on this phone first.

**Remote wipe** (off by default; not tried on a phone yet): lets you erase Island from your VictorLinux coordinator if you lose the phone. You turn it on or off from DroidCommand AI, and the change asks **Allow** on this phone. Once it is on, a wipe that DroidCommand AI has checked erases Island without asking, because a lost phone can't answer. Only Island is erased. After Island is gone, the remote wipe and the inactivity wipe both turn off. The VictorLinux coordinator sends the wipe, and DroidCommand AI checks the coordinator's signature before passing it on.

![Island provisioning](screenshots/03-island-provision.png)
*Placeholder: Android managed-profile provision flow.*

**Island apps on home and in the dock.** Pin to home, Pin to dock and Add to folder work for
Island apps too. Their icons keep the work badge, they open in the work profile, and when the
Island tab is locked they ask for the same unlock. A pin remembers which profile it came from, so
the same app in both profiles can be pinned twice. If the work profile is removed, its pins stop
showing; your personal pins are not affected.

**Opening Island apps.** A tap on an Island app always ends in the app or a message:

- Work apps paused: a **Work apps are paused** prompt with **Turn on**. VictorLaunch asks Android
  to turn them on (Android may ask for the work PIN), then opens the app.
- Android refused the launch: a short message says why.
- Android dropped the launch without an error: VictorLaunch tries once more without the open
  animation, then shows **didn't open** with **App info** and, when Shizuku is on, **Open with
  Shizuku** (runs `am start --user` for that app, only when you tap it).
- Every outcome is logged under `VictorLaunch/Launch`; Dev panel → Export logcat shows it.
  [Guessing] Not yet tested on a phone.

### 4. Pair to the controller

Status tiles stay empty until VictorLaunch can **authorize** DroidCommand AI **by package + signing certificate**.

The debug controller is **pre-pinned**:

- package `ai.droidcommand.app`
- SHA-256 `88:00:51:A6:D9:5D:38:DD:8D:81:E1:93:1E:17:05:48:03:87:D5:93:C3:09:43:53:99:68:E6:EF:11:A0:C8:4D`

The release cert slot is **TBD** and does not authorize.

**Ask first:** when DroidCommand AI wants to open an app, change the home layout or open a panel, VictorLaunch asks on the phone first. The prompt has **Allow**, **Deny** and **Always allow**. Settings → **DroidCommand AI full control** → **Always allow without asking** is off by default; turn it on only if you accept that DroidCommand's test key is public, so another app could be signed to look like it. Other peers stay off and never get Always allow.

1. Install DroidCommand AI (debug build) on the same phone.
2. If that APK’s cert matches the pin, VictorLaunch binds its bridge every 15 seconds and sends `node.status.get` targeted at `controller`. No Settings tap is required.
3. Settings → **Fleet** → **Pair DroidCommand AI** says whether the installed DroidCommand AI is trusted and shows its key next to the pinned one. **Check connection** runs one status pull and says in plain words what happened.
4. If the installed build has another key, **Pair DroidCommand AI** shows both keys and asks before it records an extra pairing row. A paired row never gets full control.

[Certain] DroidCommand AI builds before droidcommand-AI PR #555 export no `ai.droidcommand.app.action.BRIDGE` service, so the pull fails with "Controller offline" even when the key is trusted.

If the app is not installed, the cert does not match the pin (or extra pairing), or the bridge is not exported, the tray tells you that. It still does not fill in fake Mesh/VPN/SMS rows.

![Pairing](screenshots/04-pair-controller.png)
*Placeholder: Settings pairing section showing package + SHA-256.*

### 5. Shizuku (optional, off by default)

Shizuku lets ordinary apps call a few system APIs as **ADB (shell, uid 2000)** or **root (uid 0)**. VictorLaunch can use that for freeze/hide, force-stop, granting usage access, and some Island commands **without** being device owner.

This build does **not** vendor the Shizuku server. It talks to the **stock Shizuku app** (`moe.shizuku.privileged.api`). A later PR will embed a renamed fork (Apache-2.0, no Shizuku icons or package id). See `shizuku-embed/README.md`.

**It stays off until you turn it on.** Backup import cannot turn it on.

1. Install [Shizuku](https://shizuku.rikka.app/) (or Sui on Magisk).
2. Start its server using one of the three modes below.
3. Open VictorLaunch → Settings → **Shizuku** → enable (confirm the warning) → **Grant Shizuku permission**.
4. Status should read `ready (uid 2000)` or `ready (uid 0)`.

#### Startup modes

**Wireless debugging (Android 11+)**  
Settings → Developer options → Wireless debugging. In the stock Shizuku app, pair with the six-digit code, then start. VictorLaunch’s **Open wireless debugging** button only opens that system screen; it does not type the pairing code yet.

**adb command**  
On a computer: `adb shell sh /storage/emulated/0/Android/data/moe.shizuku.privileged.api/start.sh`  
Re-run after every reboot until a server is embedded.

**Root**  
`su -c` the same starter, or install Sui. Root is more powerful than ADB; only do this on a device you control.

#### Risks

- ADB/root can freeze, disable, and force-stop other apps, including ones you did not mean to touch.
- On some OEMs a bad `pm` command needs a reboot to undo.
- Granting usage access this way skips the system Settings toggle — you can revoke it in Digital Wellbeing / Usage access.
- Leave the toggle **off** on a shared phone.
- We never use Shizuku’s name as our app name, never ship their launcher icons, and never use `moe.shizuku.privileged.api` as our `applicationId`.

![Shizuku settings](screenshots/13-shizuku.png)
*Placeholder: enable switch, status line, three startup modes.*

### 6. Mods (optional, off by default)

Mods is a **gated** screen for four GPLv3 tools. VictorLaunch does **not** vendor their engines (Zygisk, APK rewriter, Geto UI, MMRL WebUI). It detects the **stock apps**, opens them, and uses Shizuku/root **command builders** when you already enabled Shizuku. Each item has a **root** path and a **non-root** path.

**It stays off until you turn it on.** Master switch, then a per-tool switch, each with a confirm dialog. Backup import cannot turn Mods on.

1. Home → **Mods** (puzzle icon) or Settings → **Mods**.
   Under the Mods switch, a status row shows how many of the four tools are installed, how many
   Xposed modules are on the phone, and which root manager app (Magisk, KernelSU, APatch) is
   installed, if any. **My modules** opens the My modules screen.
   Below that sits the optional **Modification Center** card: it checks `com.victorious.victorroot`
   by package and pinned signing certificate (never requesting root on startup), shows the last
   verified framework status with its timestamp (`Unknown` when missing, stale, rebooted or denied),
   and routes system changes to **Vector-V** and single-app rootless work to **LSPatch-V** via
   explicit taps. Standalone **Vector-V**, **LSPatch-V**, **Geto** and **MMRL** cards stay
   available and independent whether VictorRoot is installed or not.
2. Enable **Mods**, read the warning, confirm.
3. Enable the tool you want, confirm its risks.
4. Install the stock app if it is missing (**Download**, below), then use **Open**.

Each tool is one card: its switch, an **Installed** pill, and either **Download** (not installed)
or **Open** plus **Get latest** (installed), then up to three folding parts: **About, needs and
risks** (what the tool does, what it's good for, what it needs, its risks, and a link to how
VictorLaunch uses it; open by default until the tool is installed), **Compatibility** (Vector-V
and LSPatch-V) and **More actions** (the tool's own steps).

**Download.** Reads the latest GitHub release of the source shown under the button and fetches
it only when you tap. Tap **From: … · tap to switch** to change source. LSPosed and LSPatch offer
JingMatrix's maintained builds (Vector for LSPosed, and LSPatch) and the original repos, which are
archived. The cards are labelled **Vector-V (LSPosed)** and **LSPatch-V**, after your forks
(Victorious93/Vector-V and Victorious93/LSPatch-V). Neither fork had published a release on
2026-12-24, so downloads still come from JingMatrix's builds and the source line says so; they switch
to the forks once those publish releases. Vector's manager (`org.matrix.vector.manager`) counts as
installed for the Vector-V card.

The module pill reads **Checking modules** while VictorLaunch reads your installed apps. If that
read fails it reads **Module check failed** with a **Check modules again** button, instead of
staying on "Checking" forever. The file must come
from that repo's own release, and when GitHub publishes a SHA-256 digest the file must match it
or it is deleted.
- LSPatch, Geto and MMRL are apps: Android's installer asks you to confirm.
- LSPosed is a root module zip, not an app. It is saved to **Download/VictorLaunch**; open your
  root manager (Magisk, KernelSU or APatch), go to Modules → **Install from storage**, then
  reboot. **Install with root** runs the same install through Shizuku or root after a confirm
  (needs the MMRL switch on).

**Compatibility.** VictorLaunch reads installed apps' manifests on the phone (nothing is sent):
- LSPosed lists every Xposed module, the apps it hooks, and a pill: **Both** (works with LSPosed
  and LSPatch), **Root** (hooks system apps or the framework, so LSPosed only) or **Too new**
  (needs an Xposed API newer than 93).
- LSPatch lists the modules that work without root, and your apps sorted into **Can be patched**,
  **Already patched**, **May refuse to run when patched** (banking, payment and wallet apps that
  check Play Integrity) and **System app: use LSPosed**.

[Certain] release picking, digest checks and the compatibility rules are unit-tested
(`ModsDownloadsTest`). [Guessing] Nothing on this screen was tested on a device; the forks' asset
names are matched by pattern (manager APK, Zygisk release zip).

#### LSPosed (GPLv3, github.com/LSPosed/LSPosed)

Stock packages: `org.lsposed.manager`, `org.lsposed.lspd`.

| Path | What this build does |
|---|---|
| **Root / Zygisk** | List `/data/adb/modules` via Shizuku/root, detect names containing `lsposed` / `zygisk_lsposed` / `riru_lsposed`, open the stock manager so you can enable modules and scopes there. |
| **Non-root** | LSPosed needs Zygisk/Riru. Use **LSPatch** instead. If the manager APK is installed it can still be opened. |

**Risks:** Xposed modules run inside other apps. A bad module can steal data or break the system. Reboot to undo. Never install a module you do not trust. In-process Zygisk and the manager’s module/scope API are **not** embedded (`mods-embed/lsposed/` is a skeleton).

#### LSPatch (GPLv3, github.com/LSPosed/LSPatch)

Stock package: `org.lsposed.lspatch`.

| Path | What this build does |
|---|---|
| **Root** | Same patcher hand-off as non-root, or install LSPosed as a Magisk/KernelSU module via MMRL. |
| **Non-root** | Pick a target app, resolve its APK path with Shizuku `pm path`, open stock LSPatch to patch, then **Install patched APK** so Android’s system installer asks you to confirm. |

`lspatch.jar` is **not** vendored. This APK never silent-installs. You must allow unknown sources for VictorLaunch (`REQUEST_INSTALL_PACKAGES`).

**Risks:** Patched APKs resign the app. Play Integrity / banking apps may refuse them. Uninstall the patched package to undo. Confirm every install.

#### Geto (identified as JackEblan/Geto)

Victorious wrote **“Geto”** with no URL. This tree treats that as **[JackEblan/Geto](https://github.com/JackEblan/Geto)** (`com.android.geto`, **GPL-3.0-only**). **Confidence: 90%.** It is the well-known Android app that applies per-app `WRITE_SECURE_SETTINGS` (developer options, animations, and similar) and sits next to LSPosed / LSPatch / MMRL on a Shizuku or rooted phone. Victorious did not paste a repository URL, so this is not 100%. Unrelated “GETO” acronyms were rejected.

| Path | What this build does |
|---|---|
| **Root** | `pm grant com.android.geto android.permission.WRITE_SECURE_SETTINGS` via `su`/Shizuku-as-root, then open Geto. |
| **Non-root** | The same grant through Shizuku (ADB). Without Shizuku, only a hand-off to the stock app. |

Geto’s settings engine is **not** vendored (`mods-embed/geto/` is a skeleton).

**Risks:** `WRITE_SECURE_SETTINGS` can hide developer options and change global settings. A banking app may still detect other signals. Revoke the grant in App permissions / appops.

#### MMRL (GPLv3, github.com/MMRLApp/MMRL)

Stock package: `com.dergoogler.mmrl`. License checked: **GPL-3.0**.

| Path | What this build does |
|---|---|
| **Root** | Open MMRL to browse/install Magisk, KernelSU, and APatch modules. Optional **Install zip via Magisk / KernelSU / APatch** copies a zip you pick and runs `magisk --install-module`, `ksud module install`, or `apd module install` **only after you confirm**. Not auto-run. |
| **Non-root** | **Read-only:** a static list of well-known repo **names** (this path does not use `INTERNET` and does not download). Hand-off to stock MMRL, which itself needs root to install. |

MMRL’s WebUI and repo fetch are **not** vendored (`mods-embed/mmrl/` is a skeleton).

**Risks:** Magisk/KernelSU/APatch modules modify the system at boot. A bad zip can bootloop. Keep a recovery path.

See `mods-embed/README.md` for the later-PR embed plan.

![Mods screen](screenshots/14-mods.png)
*Placeholder: master switch off, four tool cards, stock-app hand-off buttons.*

---

## Features, step by step

#### My modules

Home → **My modules** (box icon, next to Mods) lists every Xposed module installed on the phone.
Your own modules (packages under `com.victorious.`, `ai.victorious.` or `ai.droidcommand.`) come
first with a **Yours** pill; tap **Yours** to see only those. Each row shows the module's own
description, the apps it hooks and **Open** (its screen, or its App info). Turning a module on
still happens in Vector-V or LSPatch-V.

**List root modules** shows the folders in `/data/adb/modules` (Magisk, KernelSU, APatch). That
folder needs root to read, and the listing needs Mods and Vector-V turned on; otherwise the card
says why it couldn't list them.

### Home workspace

VictorLaunch’s home is a **Lawnchair-lineage** workspace (Launcher3
ideas: pages, dock, folders, widgets, icon packs, gestures). It is
**not** a vendored Lawnchair APK. Quickstep recents are not included.

- Swipe **up** to open the app drawer. Swipe **down** to focus search.
- Swipe **left / right** (or the pager) for extra pages.
- **VictorSpaces.** Tap **Personal** (or **Developer**) beside the page label, or long-press the
  page label, to switch between two independent home layouts (pages, dock, folders and dock
  widget). Apps, privacy controls and global settings stay shared; backup, controller bridge
  changes and auto-placement continue to target Personal. Switching waits for Undo or pending
  widget setup. [Certain] unit-, Robolectric- and emulator-tested. [Guessing] Not tested on a
  phone yet.
- **VictorSpaces recovery.** Settings → **Setup & backup** → **VictorSpaces recovery**:
  **Export Space layouts…** (or **Share Space layouts…**) saves the Personal and Developer docks,
  pages and folders as a versioned file (schema version 1). The file holds layouts only: no
  widgets or widget ids, hidden or locked apps, PINs, controller pairing or keys.
  **Import Space layouts (preview first)…** checks the file and shows which Spaces it holds, with
  page, dock and home-item counts and anything skipped (damaged or off-grid items, widgets).
  Nothing changes until you tap **Import**. Corrupt files, other schema versions, launcher backups
  and files carrying secrets or grants are refused and your layouts stay as they are. Spaces not in
  the file stay as they are, and widgets already on a Space stay.
  Before an import, the layouts on the phone are kept as the **last working layout**.
  **Restore last working layout** puts them back in one tap; the layouts showing now are kept
  instead, so the roll back can be undone. **Keep current layouts as last working** accepts the
  layouts showing now. After a clean Home start, the current layouts are kept as known-good unless
  an import or roll back is still waiting for that choice.
  **Safe Mode.** If Home starts and never draws 3 times in a row, each within 10 minutes of the
  one before, VictorLaunch opens in Safe Mode: Personal Space, and the Developer, Network Monitor
  and Mods buttons hidden. A banner on Home offers **Restore last working layout** and **Exit Safe
  Mode**; **Leave Safe Mode** is also in the same Settings section. A clean start resets the count.
  [Certain] unit- and Robolectric-tested. [Guessing] Not tested on a phone yet.
- **Page scroll effect.** Settings → **Dock & icons** → **Page scroll effect** picks Slide (the
  default), Cube, Fade or Zoom for swipes between home pages and the Fleet dashboard. Borrowed from
  Nova. [Certain] the page math is unit-tested. [Guessing] Not tested on a phone; the cube's turn
  direction and depth may need tuning on a real screen.
- **Lock home layout.** Settings → **Dock & icons** → **Lock home layout** stops adding,
  removing and rearranging on home and in the dock (pin from the drawer, Remove, widgets, dock
  widget, swipe folders, icon swipes). A short note says why when you try. Opening apps and
  folders still works. A controller's `layout.set` and a backup import are not blocked, because
  each already asks you to confirm on the phone. Borrowed from Nova. [Guessing] Not tested on a
  phone yet.
- **Add new apps to home.** Settings → **Dock & icons** → **Add new apps to home** (off by
  default) puts an icon on the first free home cell for each app installed after you turn it on,
  checked while the home screen is open (about every 15 seconds). Apps already on home, in the
  dock or a folder, hidden apps and Island apps are skipped, and at most 10 are added at once (a
  phone restore won't fill page after page). While the layout is locked nothing is added. From
  Pixel Launcher and Lawnchair. [Certain] the choice of apps is unit-tested. [Guessing] Not tested
  on a phone yet.
- Swipe right from the first home page to open the **Fleet dashboard** (live status of fleet apps).
- Long-press an app in the drawer or on the workspace for shortcuts, pin to workspace/dock, or
  start a **folder**: **New folder** makes a folder holding just that app (named Folder, Folder 2
  and so on), and **Add to** *folder name* in an app's drawer menu puts it into a folder already on
  home (locked folders aren't listed; unlock one first). A home icon's menu has **Move to** *folder
  name*, which moves that icon into the folder. Home icons and folders also have **Move left**,
  **Move right**, **Move to previous page** and **Move to next page** (shown only when the move is
  possible; a full page or the last lone icon doesn't move). Widgets have the same moves in their **⋮** menu. A folder shows small icons of its first four apps
  (a locked folder shows none). Inside an open folder, long-press an app for **Move left** and
  **Move right** (the first four make the folder's preview) or **Remove from here** to take it out; a folder left with one app turns back into that app's icon. Hidden apps
  don't show in folders. Long-press a folder and pick **Rename folder** to
  name it (up to 40 characters). To take a folder off home, long-press it and pick **Remove folder
  from home**; its apps stay in the drawer.
- The dock's app-drawer button shows only while the dock is empty. Once you pin apps there it hides,
  and swipe up (or any gesture set to **Open app drawer**) opens the drawer. If you rebind every
  gesture away from the drawer, the button comes back so the drawer is never out of reach.
- **Undo.** After you remove an app or a folder from home, a bar offers **Undo** for 6 seconds. It
  puts the item back where it was. Widgets come back too: VictorLaunch keeps a removed widget's
  slot until Undo runs out, then lets it go (and on the next fresh start, if VictorLaunch was
  closed in those seconds).
- **Swipe-to-open folders.** Long-press a home folder and pick **Tap opens first app, swipe up
  opens folder**. The folder then opens its first installed app on a tap (shown as "Tap: …") and
  opens as a folder when you swipe up on it. Long-press again and pick **Tap opens the folder** to
  undo. Borrowed from Nova. [Certain] the tap and swipe choice is unit-tested. [Guessing] Not
  tested on a phone yet.
- Tap the widget button to bind a system `AppWidget` (Android may ask
  for bind permission). [Likely] some providers need a configure
  activity that can fail.
- **Edit icon and label** (Nova style). Long-press any app → **Edit icon and label**. Type a new
  label, or leave it blank to keep the app's own name. To change just this app's icon, tap
  **Pick from …** under an installed ADW / GO / Nova icon pack, search the pack's icons (the box
  starts with the app's name) and tap one. The change shows everywhere the app appears: home, dock,
  drawer and folders. A picked icon is shown as drawn, without the theme's tint. **Reset** puts the
  app's own icon and name back. Edits are kept in launcher prefs and are part of a backup export. [Certain] storage, validation and icon search are unit-tested. [Guessing] Not tested on a
  phone yet.
- **Swipe-up actions on icons** (Nova style). Long-press an app on the home workspace or in the
  dock → **Swipe-up action…** and pick what a swipe up on that icon does: open the drawer, expand notifications, open
  search, open the fleet tray, launch another app, or lock the screen. A tap still opens the app.
  Pick **None** to clear it. Icons without a swipe action ignore swipes, so swiping up over them
  still opens the drawer. The action belongs to the app, so it works on its home icon and its dock
  icon alike. If the dock is hidden behind its handle, swipe the handle first. [Certain] storage and the
  swipe test are unit-tested. [Guessing] Not tested on a phone yet.
- Every widget has a **⋮** button in its top-right corner. **Make a stack: add a widget** opens the
  widget picker and puts the widget you pick in the same spot, Smart Launcher style. Swipe up or down
  inside a stack to move between its widgets; dots on the right show which one is showing. The same
  menu removes the widget showing or the whole stack (up to 8 widgets per stack). A stack is saved
  as one widget slot, so backups and older builds still read it. [Certain] stack add, remove and
  order are unit-tested. [Guessing] Swiping inside a widget that scrolls itself (a long list widget)
  may fight with the stack swipe; not tested on a phone yet.
- **Long-press a widget to move, resize or remove it.** Long-press a home widget until it buzzes. It gets a glowing cyan-to-magenta outline and a small menu with **Remove**, **Resize**, **Reconfigure** (only if that widget has a settings screen) and **Done**. Keep holding after the long press and drag to move it, or lift your finger and drag it afterwards. The widget snaps to grid cells and won't land on another icon, folder or widget; if you drop it on a taken spot it stays where it was. Drag a round handle on a corner or edge to resize it in cells. Handles only appear in the directions the widget allows, and the size stays within the widget's own minimum and maximum. After a resize the widget is told its new size so it redraws. Tap **Done**, or tap an empty spot outside the widget, to leave edit mode. The first move or resize by cells fixes every item on that page to its current cell, so the rest of the page stays where it was and empty cells stay empty. Positions and sizes are saved with the home layout, survive a restart, and are kept in launcher backups and Space layout exports; older backups without them still import and keep the old flowing layout. The **⋮** menu still works as described below. [Certain] cell placement, collision checks, resize limits and backup round-trips are unit-tested. [Guessing] Not tested on a phone or emulator yet.
- **Move or resize a widget.** **⋮** → **Move or resize** puts the widget in edit mode: drag it onto
  another item on the page and it takes that item's place (dropped past the last item, it goes last);
  drag the round handle in its bottom-right corner to change its size in cells (an outline and a
  *width × height* label show the new size while you drag), then tap the check mark. Widths go up to
  the page's columns and heights up to its rows (6 at most). The **⋮** menu's **Move left**, **Move
  right** and **Move to previous / next page** work for widgets too. Widget heights now follow the
  page's row height, so a widget 2 rows tall lines up with two rows of icons. After a resize
  VictorLaunch tells the widget's app its new size, so most widgets redraw to fit. [Certain] the
  resize limits and the drop rule are unit-tested. [Guessing] Not tested on a phone yet.
- **Customize a widget's look.** **⋮** → **Customize look…** has **Size** (width and height steps),
  **Card behind the widget** (a colour from the swatches or a hex code, and an opacity slider) and,
  for VictorLaunch's own widgets (fleet status, device, Network Monitor and GitHub), **Text**: font
  (Default, Sans, Condensed, Medium, Serif, Mono, Casual), Bold, text size (70% to 160%), title colour,
  text colour, and whether the main line keeps its green / amber / red status colour. Each change saves
  at once; **Reset look** goes back to the theme. Another app's widget draws its own text, so a
  launcher can't change its font or text colours: for those you get size and the card only. A
  widget you never customized keeps following the fleet theme. Looks are saved per widget, in their
  own preferences file, and are not in launcher backups (a restored widget gets a new id anyway).
  [Certain] the look's saving and colour rules are unit-tested. [Likely] fonts reach the widget
  as text spans, which Android passes to the home screen. [Guessing] Not tested on a phone yet.
- Settings → **Fleet theme** is the source of truth for light / dark /
  neon fleet / Material You. VictorLaunch publishes it to other fleet
  apps (read-only ContentProvider + change broadcast, package+cert
  verified). See `docs/specs/FLEET_THEME.md`.
- Settings → **Fleet theme** also sets icon style: system, monochrome /
  themed, accent-tint, or an ADW / GO / Nova icon pack.
- Settings → **Home (Lawnchair lineage)** still lists installed icon
  packs. Picking a pack selects the icon-pack style.
- Hidden apps (Settings → Lockdown) do not appear.
- Locked apps prompt **BiometricPrompt** (or the device PIN) before they open.

[Certain] the workspace compiles in this tree. [Guessing] gestures and
widget bind on a phone — nothing here was device-tested.

![Workspace](screenshots/05-workspace.png)
*Placeholder: pinned icons on the wallpaper.*

### At a Glance

The first home page opens with a short strip, like the Pixel launcher and Lawnchair:

- the date (tap for your calendar app)
- your next alarm, when it is within 12 hours (tap for the clock app)
- your next calendar event, when it is within 12 hours, plus today's or tomorrow's all-day event (tap to open it). This line is **off** until Settings → **At a Glance** → **Next calendar event** is on and you allow Calendar.
- **Charging, 64%**, **Charged** or **Battery low, 9%** (tap for battery usage)

It refreshes once a minute while shown. Alarm and battery use public Android APIs and need no permission. Nothing is stored or logged. Turn the whole strip off in Settings → **At a Glance**. Weather is not included. [Certain] the wording and the 12-hour window are unit-tested. [Guessing] Not tested on a phone yet.

### Home status bar

Settings → **Dock & icons** has two switches, both off by default. **Hide the status bar on home**
hides it while VictorLaunch is in front (including the drawer and Settings, which are part of
VictorLaunch); swipe down from the top edge to see it for a moment. **Dark status bar icons** makes
the clock and icons dark, for light wallpapers. Other apps keep their own status bar. Both are part
of a backup's home look. [Certain] storage is unit-tested. [Guessing] Not tested on a phone yet.

### Wallpaper moves with the pages

Settings → **Dock & icons** → **Wallpaper moves with the pages** (off by default): the wallpaper
slides a little as you swipe between home pages, from its left edge on the Fleet dashboard to its
right edge on the last page. Off, it stays centred. It only moves if the wallpaper is wider than
the screen, which Android decides when you set it. Part of a backup's home look. [Certain] the
offsets are unit-tested. [Guessing] Not tested on a phone yet.

### Folder preview and background

Settings → **Dock & icons** → **Folder preview**: Grid (two by two, the default), Stack, Fan or
Line, for the first four apps a folder on home shows. **Folder background**: Rounded square (the
default), Circle or None. A locked folder still shows no app icons. Part of a backup's home look.
[Certain] the layouts are unit-tested to stay inside the folder. [Guessing] Not tested on a phone yet.

### App open animation

Settings → **Dock & icons** → **App open animation**: System (the phone's own, the default),
Zoom, Fade, Slide up or None. It applies to apps you open in VictorLaunch: home, the dock, the drawer and
search, plus app shortcuts and fleet app actions (App info keeps the phone's own). Android may still use its own animation on some phones or when animations are turned off
in Developer options. Part of a backup's home look. [Certain] the choice is stored and unit-tested.
[Guessing] Not tested on a phone yet.

### Infinite scroll

Settings → **Dock & icons** → **Infinite scroll** (off by default): a swipe past your last home
page lands on the first home page, and a **Next page** gesture does the same. The Fleet dashboard
stays to the left of the first page, so the wrap only goes from the last page to the first, not
back the other way. It's part of a backup's home look. [Certain] when a swipe wraps is
unit-tested. [Guessing] Not tested on a phone yet; the pager's edge glow may show briefly before
the jump.

### Drawer categories

The chips under the search box sort your apps: **Fleet, Arcade, AI, Browsers, Messaging, Social,
Media, Photos & Camera, Games, Work, Dev & Security, Tools, Files, App stores, Travel, Learn & Read,
News, Shopping, Money, Health, Smart Home, System, Other**.
Only chips with apps show. **Fleet** holds fleet apps, matched by exact package from the fleet feed
and the built-in fleet list, and each fleet app also shows in its normal category: Victorious
Browser is in Fleet and Browsers, VictorSMS in Fleet and Messaging, VictorFiles in Fleet and Files.
Your standalone apps (MatchVictorious, VictoryPed, Akbar Academy) and Termux are sorted like any
other app.

**Browsers** holds Chrome, Firefox, Brave, Edge, DuckDuckGo, Opera, Samsung Internet and other
browsers. **Messaging** holds SMS and chat apps (Messages, WhatsApp, Telegram, Signal, Messenger)
together with Phone, Dialer and Contacts. **Photos & Camera** holds gallery, photo and camera apps,
apart from music and video in **Media**. **Files** holds file managers such as Files by Google,
Solid Explorer, MiXplorer, Samsung My Files and VictorFiles. Email stays in **Work**, and Google
Wallet is in **Money**.

Apps are sorted in this order: a category you picked for the app; your Arcade games; what Android
says the app opens (browsers, messaging, phone, contacts, gallery, camera, maps, email); a table of
well-known apps; the category the app declares about itself; whole words in its name and package
(so "Codec" is not taken for a code tool and "Driver" is not taken for Drive); then System for
system apps, else Other.

**Arcade** holds your Victorious Arcade games by exact package: Dolphin-V
(`org.dolphinemu.dolphinemu`), Vita3K (`org.vita3k.emulator`), Ship of Harkinian from
Shipwright-Ports-V (`com.linkzenic.soh`), VictorLink64 (`org.victoriousframework.victorlink64`) and
Victor Zombies (`com.victorious.zombie`), plus their `.debug` builds. BOZ stays out of Arcade, as you
asked. Dolphin-V and Vita3K keep upstream's package names, so the upstream apps land in Arcade too.

**App stores** holds store and repository apps: Play Store, F-Droid, Droid-ify, Neo Store, Aurora
Store, Obtainium, Accrescent, App Lounge, Galaxy Store and other known stores, any app that Android
lists as an app market, and apps with words like "app store" in their name.

If an app still lands in the wrong place, long-press it → **Categories…** and pick one under **Sorted into**;
**Automatic** undoes your pick. Your picks are kept on this phone and in a backup file. [Certain]
the sorting rules are unit-tested (`AppClassifierTest`), and so is carrying picks in a backup
(`BackupCategoryPicksTest`). [Guessing] Not tested on a phone yet.

### Settings per app

Long-press any app → **Settings while open** to pick settings that change only while that app is
open: **Developer options**, **USB debugging**, **Wireless debugging**, **Animation speed**,
**Stay awake while charging** and **Pop-up notifications**. **As is** leaves a setting alone.
VictorLaunch changes them just before it opens the app (tap, search, gesture, shortcut or split
screen) and puts them back when home shows again, after a crash or a reboot too. A setting you
changed yourself while the app was open keeps your change. Switching straight to another app from
Recents keeps the changes until you come home.

It needs `WRITE_SECURE_SETTINGS`, granted once with **Grant with Shizuku** (in the dialog or in
Settings → Safety & power → **Settings per app**). After that it works without Shizuku. Turning
off USB or wireless debugging stops Shizuku if you started Shizuku that way. Settings → Settings
per app lists the apps you set up, with **Edit**, **Clear** and **Put them back now**. These
choices are not in the backup. The idea comes from Geto (JackEblan/Geto); the code is
VictorLaunch's own. [Certain] the apply and restore rules are unit-tested (`PerAppSettingsTest`).
[Guessing] Not tested on a phone yet; some apps may also check other signs of developer mode.

### Drawer scrolling

On the full app list (Personal → All, or Island), an **A to Z bar** runs down the right edge. Tap or
drag on it to jump to the first app under that letter; a large bubble shows the letter while your
finger is down. Accented names file under the plain letter (Éclair under E), and names that don't
start with A to Z sit under **#**. The bar hides while you search or look at another tab.

Settings → **Dock & icons** → **App drawer grid** also has **Remember drawer position** (open
where you left it, kept in memory until VictorLaunch restarts) and **Close drawer after opening
an app**. Both are off by default. All three are part of a backup's home look. [Certain] the
letter index and the switches' storage are unit-tested. [Guessing] Not tested on a phone yet.

### Home button

Pressing **Home** while VictorLaunch is already in front first closes an open panel (drawer, search,
Settings and the rest), then goes back to the main home page. Pressing it again on the main page
runs the action set in Settings → **Home gestures** → **Home button, again on home**: open the app
drawer, open search, open the fleet tray, expand notifications, launch an app, lock the screen or open Recent apps.
It does nothing until you pick one. A Home press from another app just brings you home as before, with the app drawer closed if you opened the app from it.
Borrowed from Nova. [Certain] the decision (panel, then main page, then action) is unit-tested.
[Guessing] Not tested on a phone yet; some phones' gesture navigation may not deliver a second Home
press to the launcher.

### More gesture actions

Besides opening the drawer, search, an app and the rest, a home gesture, the Home button or an icon
swipe can now **Go to the main page**, **Expand quick settings** or **Show or hide the dock**.
Quick settings also works as a headset trigger from any app. A dock hidden this way shows its small
handle so you can bring it back with a tap or the same gesture; it comes back on its own the next
time VictorLaunch starts.

A home gesture or the Home button can also **Jump to a page**: pick the Fleet dashboard or Home page
1 to 20. A page you haven't made yet goes to your last page. It isn't offered for icon swipes or
headset triggers. Backups keep the page.

**Open an app shortcut** opens one of the shortcuts an app shows when you long-press it (for
example a new message or a saved route). Pick the app, then the shortcut. A locked app asks for
your fingerprint or PIN first, as a tap on its icon does. If the app later removes the shortcut,
the gesture says so instead of opening anything. Android only lists shortcuts to the default home
app, so VictorLaunch has to be yours. Personal apps only; not for icon swipes or headset triggers.
[Certain] the stored target and its checks are unit-tested. [Guessing] Not tested on a phone yet.
[Certain] which gestures offer each action is unit-tested. [Guessing] Not tested on a phone yet.

### Page overview

Open it from the line above the dock: tap **Home N of M · tap for pages**, or the pages button
next to **Add widget**. From there you can add a page, delete an empty page (with Undo), reorder
pages and pick the main page. You can also set a home gesture (Settings → **Home gestures**) or the
Home button to **Page overview**.

It lists every home page with how many items it holds, and lets you:
- **Go** to a page.
- **Move up** / **Move down** to swap a page with its neighbour. The main page follows its apps.
- **Make main** to pick the page that home opens on and that Home and "Go to the main page" return
  to.
- **Delete** an empty page. Later pages move down one, and **Undo delete** puts it back while the
  list is open.
- **Add page** to add an empty page at the end, up to 32 pages.

Nothing changes while the home layout is locked. The main page and added empty pages are part of
a backup's home look. Pinch in still opens the drawer unless you change it. [Certain] the page
moves are unit-tested. [Guessing] Not tested on a phone yet.

### Recent apps and Lock screen

Any home gesture, headset trigger, the Home button or an icon swipe can be set to **Recent apps**
or **Lock screen**. Both go through one optional accessibility service, **VictorLaunch gesture
actions** (Settings → Accessibility), which is off until you turn it on. It runs only those two
system actions, and only when you made that gesture: it reads no screen content and receives no
events. With the service off, the gesture shows a note and opens Accessibility settings. Older
builds called the service "VictorLaunch gesture lock". [Certain] which gestures offer it is
unit-tested. [Guessing] Not tested on a phone yet.

### Terminal and toolbox shortcuts

VictorLaunch has no shell of its own. Instead, two shortcuts open the fleet apps that do:

- **Open VictorSuite terminal** opens VictorSuite's terminal screen (package `com.termux`, so a
  stock Termux in its place opens too).
- **Open DroidCommand toolbox** opens DroidCommand's Toolbox screen through its public
  `OPEN_TOOLBOX` action. Commands run there, with DroidCommand's own Allow step.

- **Ask DroidCommand** opens DroidCommand's chat through its public `OPEN_CHAT` action. Long-press
  the drawer's mic for it too (a tap is still voice search). VictorLaunch passes no audio or text.

Set any of these on a home gesture, the Home button or an icon swipe in Settings → **Home gestures**,
or type "terminal", "shell", "adb", "toolbox" or "assistant" in drawer search. If the app isn't installed, or
is too old to have the screen, a short note says so. VictorLaunch passes nothing to either app and
needs no new permission. [Certain] the mapping and search words are unit-tested. [Guessing] Not
tested on a phone yet.

### Headset triggers

Settings → **Home gestures** → **Headset** lists two triggers, **Headset connected** and
**Headset disconnected**. Both do nothing until you pick an action: Launch app, Expand
notifications, Lock screen, Recent apps, Open app drawer or Open search.

- A trigger fires when a wired, USB-C or Bluetooth headset connects or disconnects, using
  Android's audio device callback. No permission is needed.
- Expand notifications, Lock screen and Recent apps run from any app. Launch app, Open app drawer and Open
  search run only when the home screen is in front. [Likely] Android blocks a launcher from
  opening apps while another app is in front.
- A headset that is already connected when VictorLaunch starts does not count as "connected".
- [Likely] A Bluetooth headset reconnecting after the phone sleeps fires "connected" again.
- [Guessing] Not tested on a phone yet.

**Headset button presses.** The same section lists **double press**, **triple press** and
**long press** of the headset button. They need the optional accessibility service
**VictorLaunch headset buttons** (Settings → Accessibility; the section has a shortcut and
shows whether it is on). That service only looks at the headset-button key and reads no screen
content, but Android's consent screen still lists key filtering.

- Wired and USB-C headsets only. Bluetooth buttons go to the media app through Android's media
  session and never arrive as keys.
- The press is not taken away from your music app, so play/pause still works, and a double
  press may also skip a track in some players. Long press may also start your phone's assistant.
- The section shows the time of the last button press the service saw, so you can check it on
  your phone. [Guessing] Some phones hand the headset key straight to the media system before
  accessibility services see it; if "Last button press seen" never changes, this feature can't
  work on that phone.

### Add-ons
Settings → **Add-ons** lists the extras you can switch on or off, each with its widget and settings:
Fleet status, DroidCommand assistant, Router VPN, Pyra Claw dashboard, Network Monitor, extra search
results, PC keyboard and mouse, device widgets, Recent apps and Root modules. None asks for a new
permission, and only Root modules lists anything that needs root.
- **Off** hides the add-on's buttons and tiles (for example the Ask DroidCommand buttons, or the VPN
  tile on the Fleet page) and takes its own widgets out of the widget list. Nothing is uninstalled
  and its settings stay; switching it back on brings everything back.
- **Add widget** places the add-on's widget on the home screen. The Pyra Claw dashboard is the Pyra
  Claw app's own widget, placed through VictorLaunch.
- An add-on that needs a fleet app (DroidCommand AI, Victorious Mesh or VictorMango, Pyra Claw) says
  so and offers **Get it** until that app is installed and signed with a pinned key.
- Network Monitor keeps its switch and permissions on its own screen (**Open**).
- **Recent apps** opens Home gestures, where you set a gesture or the Home button to Recent apps.
  It uses VictorLaunch's gesture accessibility service, not Usage Access, and needs no root.
- **Root modules** opens Mods: VictorRoot manages Magisk, KernelSU and APatch modules, and My
  modules lists them when root can read them. Without root it says root isn't available.
- **DroidCommand AI widget** (from the DroidCommand assistant add-on): a solid dark card with an
  **Ask DroidCommand…** box and four buttons with icons: **Chat**, **Toolbox**, **Notes** and
  **Automate**. Made one row tall it keeps the Ask box, **Chat** and **Toolbox**. The Ask box opens
  the Ask box over home, and DroidCommand asks you to allow each question. Every tap checks
  DroidCommand's signature again. When DroidCommand isn't installed from the fleet the card says
  **Not on this phone yet** with **Get it**, which opens the Fleet page; when the add-on is off it
  says **Switched off in Add-ons** with **Turn on**, which opens Settings at Add-ons. Nothing
  switches on by itself and nothing runs a command.
- **QuickSwitch** (the Magisk module that makes a launcher the Recents screen) only works with
  launchers that include Quickstep recents. VictorLaunch doesn't, so it isn't offered here.
[Guessing] Not tested on a phone yet.

### Search bar

A search bar sits above the dock (Settings → **Dock & icons** → **Search bar above the dock** turns
it off). From left to right:
- **Search**: opens the drawer with the search field ready.
- **Mic**: opens the drawer and starts voice search straight away.
- **Assistant**: opens your phone's assistant (whatever Android has set as the default).
- **Store**: opens an app store. If you have one store, it opens. If you have several (Play Store,
  F-Droid, Aurora, Galaxy Store, Obtainium and so on), VictorLaunch asks which, with **Always use
  this store**. Long-press the store button to forget that choice and pick again. Installed Victorious Store release and debug builds now appear separately in this picker and the App stores category; choosing one opens its normal launcher screen. This does not share an app list, start an installation, change an existing default, or replace the current Fleet Install / Update path. Store installation and update support are still planned in VictoriousStore.
- Today's date.

The drawer's search field, above the Home and Island tabs, has the same assistant and store buttons next to its mic. Stores are found from
Android's app-market category, apps that open `market://` links, and a short list of well-known
stores that are installed. Only the package list is read; nothing is sent.

### Dock

- Up to five apps plus the drawer button.
- Long-press an app in the drawer to add it to the dock. When the dock is full, room is made from
  apps it no longer shows (hidden or uninstalled) first; otherwise the oldest dock app leaves and a
  short note names it.
- Long-press an app in the dock for **Move left**, **Move right** and **Remove from here** (it
  stays in the drawer). After Remove, **Undo** shows for a few seconds and puts it back in the same
  place, unless the dock has filled up since. Refused while **Lock home layout** is on.
- **Dock widget.** Long-press an empty part of the dock → **Add a widget to the dock** and pick one;
  it sits above the dock icons, Lawnchair 15 style. The same menu replaces or removes it. Settings →
  **Dock & icons** → **Dock widget height** sets its height.
- **Dock style.** Settings → **Dock & icons** → **Dock background** turns the panel behind the dock
  on or off, with **Corner radius** (0 to 40 dp) and **Background opacity**. **Labels under dock
  icons** hides dock labels while keeping them on the home grid and in the drawer.
- **Icon shape.** Settings → **Dock & icons** → **Icon shape** picks Circle (the default),
  Squircle, Rounded square, Square or Teardrop. It applies to app icons on home, in the dock and in
  the drawer when you close the screen. Icons from an icon pack are clipped to the shape too.
  Borrowed from Nova.
- [Certain] the settings round-trip and clamp in unit tests. [Guessing] Not tested on a phone yet.

### URL Tools

Settings → **URL Tools…**, drawer search (try "url", "unshorten", "utm"), the command palette, Share → **URL Tools**, or Open with **Open with URL Tools**. The screen reads the clipboard when it opens; there is also a **Paste** button.

- **Safety check** is offline only (punycode/IDN, raw IP hosts, http vs https, suspicious TLDs, long or heavily encoded URLs, known shorteners). **Scan with VirusTotal** is optional and runs only when you tap it, using an API key you paste (free VirusTotal key). The key is stored in EncryptedSharedPreferences / Keystore, excluded from Android backup, never logged, and never included in `config.export`. The verdict and per-engine counts (malicious / suspicious / harmless / undetected) are shown. Google Safe Browsing is not included in this version because it would need a second API key.
- **Expand** follows redirects step by step (HEAD, then GET on 405/501 or a redirect with no Location), up to 10 hops, with no cookies and without rendering the page. Each hop and the final URL are listed. This is the only action that contacts the user-supplied URL's hosts, and only after you tap it.
- **Shorten** uses the public is.gd API (no key). The shortener sees the link; the screen says so.
- **Clean link** strips tracking parameters (`utm_*`, `fbclid`, `gclid`, and similar) and leaves functional query parameters alone.
- **Copy**, **Share**, **Open in browser** (prefers Victorious Browser if it is installed), and a **QR code** of the current URL.

Nothing is sent anywhere without an explicit tap. URL Tools is not exposed as an external-node bridge operation.

### Notification badges

Settings → **Notification badges**. Off by default. Turn the switch on, then grant **notification access** to VictorLaunch in system Settings. Icons show a count dot; long-press shows up to three short previews (title and text). Ongoing and grouped-summary notifications are ignored.

Notification content stays in memory only. It is never logged and never written to `config.export` or a backup. Turning the switch off clears the in-memory previews immediately; you can also revoke access in system Settings. Backup import cannot turn this on. Personal and Island (work profile) notifications for the same package share one badge.

### Theme gallery

Settings → **Theme gallery…**, or Dock & icons → **Theme gallery**. One tap applies a palette (including **Neon ring**: charcoal `#0B0F1A`, cyan `#00E5FF`, magenta `#FF2BD6`) and publishes it through the existing fleet theme provider. Installed ADW/GO/Nova/Atom icon packs show a row of preview icons from the pack's `appfilter.xml`; tap a row to apply it (same path as Dock & icons).

### Fleet theme

Settings → **Fleet theme**.

1. Pick **Neon fleet palette** (default), **Dark**, **Light**, or
   **Material You accent**. Material You uses Android 12+ system
   accent/neutral colors. Below API 31 it falls back to neon.
2. Pick how **third-party app icons** look: system, monochrome/themed,
   tinted with the accent, or an installed icon pack.
3. The workspace, folders, drawer, dock, status chips, and fleet
   AppWidgets follow that palette immediately.
4. Other fleet apps are notified with
   `com.victorious.launch.action.FLEET_THEME_CHANGED` (explicit, pinned
   packages only) and can query
   `content://com.victorious.launch.theme/current`. Unpinned callers are
   refused.
5. **Dark theme on a schedule**: Off (default), **Follow the phone** (uses
   Android's own dark theme setting), or **Between two times** (start and
   end in 30-minute steps; the window can run past midnight). During the
   window the **Night theme** (Dark, Neon fleet or Neon ring) replaces the
   theme picked in step 1, and other fleet apps get the same change.
   Outside it, your picked theme stays. Home checks twice a minute, so a
   switch can take up to 30 seconds. Times only: no location is used.

[Certain] the JSON schema, caller pin checks and the schedule window (including past midnight) are unit-tested.
[Guessing] the scheduled switch on a phone is not tested yet.
[Guessing] live apply in another APK — not device-tested.

![Fleet theme](screenshots/15-fleet-theme.png)
*Placeholder: theme mode and icon-style radios.*

![Dock](screenshots/06-dock.png)
*Placeholder: bottom dock on charcoal with cyan/magenta accents.*

### App drawer

1. Tap the grid button on the dock.
2. **Personal** lists user-profile launchers.
3. **Island** lists work-profile launchers (`LauncherApps` across `UserManager.userProfiles`).
4. If “Lock Island tab” is on, the Island tab asks for biometrics first.
   **Most used** is one row at the top of **All** with the apps you open most, strongest habit
   first. It counts opens from VictorLaunch itself (the same counts as Settings → **Search** →
   **Rank by use**, which must be on), so it needs no Usage Access permission and apps you open
   from elsewhere don't count. Older habits fade with a 14-day half-life. It hides while you search
   or pick another tab; turn it off in Settings → **Dock & icons** → **App drawer grid**. [Guessing]
   Not tested on a phone yet.
   A **New (n)** chip appears after **All** when apps were installed in the last 7 days; it lists
   them newest first. It reads the install time Android already reports to launchers, so no new
   permission. [Guessing] Not tested on a phone yet.
   Search matches the start of a name, the start of any word, initials and loose letter order.
   Accents don't matter ("cafe" finds Café), and a capital inside a name starts a new word, so "yt"
   finds YouTube and "app" finds WhatsApp. [Certain] unit-tested.
   **Your own categories.** Tap **+ Category** in the chip row and name it, for example
   *Important*, or long-press any app → **Categories…** and type a name under **Your categories**.
   An app can be in as many of your categories as you like: tick or untick them in **Categories…**,
   or use **Add to** / **Remove from** *category* in the long-press menu. Your categories show as
   chips before the automatic ones. With one selected, the row under the chips has **Rename** (up to
   30 characters), **Move left**, **Move right** and **Delete category**, which asks first; deleting
   a category never uninstalls anything. [Guessing] Not tested on a phone yet.

5. Tap the **mic** in the search field to search by voice. The first time, a short note explains
   the microphone use before Android asks. Say "open Spotify" to open the top match (locked apps
   still ask for biometrics), "command logcat" to put `>logcat` in search so the command palette
   offers it (nothing runs until you tap and confirm there), or anything else to search. Tap the
   mic again to stop. It uses the headset mic when one is connected: Android 12+ through the
   communication-device route, older Android through Bluetooth SCO; a wired headset mic is
   already the default input. [Likely] The phone's speech recognizer (often Google) does the
   recognition and may need a network connection. [Guessing] Not tested on a phone yet.

6. **Math, units and the web.** Type a sum such as `2*(3+4)`, `17 % 5`, `2^10` or `sqrt(81)` and a
   `= 14` row appears above the apps; tap it to copy the answer. Type a conversion such as `5 km to mi`,
   `70 f to c`, `2 cups in ml`, `60 mph to km/h` or `1 gib to mb` for a converted row (length, mass,
   volume, time, speed, data, area, temperature). Both run on the phone with no network. A
   **Search the web** row is always last; tapping it opens your words on the engine picked in
   Settings → **Search** (DuckDuckGo by default; also Brave, Startpage, Google, Bing, Ecosia, Kagi,
   Wikipedia, your phone's search app, or a custom `https://…%s` address). Nothing is sent until you
   tap. Settings → **Search** turns either row off. `>` queries stay with the command palette and are
   never sent to the web. [Certain] the parser, units and URLs are unit-tested. [Guessing] Not tested
   on a phone yet.
   With VictorBots installed, an **Ask VictorBots** row sits above the web row. Tapping it hands your
   words to VictorBots' own **Ask a bot** screen, where you pick the bot; nothing goes to VictorBots
   until you tap. VictorBots has no published release yet, so VictorLaunch can't check its signing key;
   the row only shows when the installed VictorBots has that screen.

7. **Contacts (optional, off by default).** Settings → **Contacts in search** → turn on, read the note,
   then allow Contacts when Android asks. Drawer search then lists up to three matching contacts by
   name (prefix, word or initials, like app search) or by number (three or more digits). **Call** opens
   your dialer and **Text** opens your messaging app with the number filled in; VictorLaunch never
   dials or sends itself, and needs no phone or SMS permission for this. Tap the name to open the
   contact. Contacts are read for each search, kept in memory only, never logged and never written
   to a backup or `config.export`. Turn the switch off, or revoke Contacts in App info, to stop.
   [Certain] matching and ranking are unit-tested. [Guessing] Not tested on a phone yet.

8. **App shortcuts.** Search also finds the shortcuts apps publish for the launcher, the same ones
   you see when you long-press an app: a Spotify playlist, a Slack channel, a Maps destination,
   "New incognito tab". Type two or more letters of the shortcut or its app (`liked`, `spotify`) and
   tap a row to jump straight there. Shortcuts are read each time the drawer opens, only from apps
   shown in it, and only while VictorLaunch is the default home app (Android gives shortcuts to
   that app alone). Settings → **Search** → **App shortcuts** turns it off. Borrowed from Sesame.
   [Certain] matching is unit-tested. [Guessing] Not tested on a phone yet.
9. **Rank by what you open.** Among apps (and app shortcuts) that match equally well, the ones you
   open most come first, Sesame style. Each launch adds to an app's count and counts halve every two weeks, so old
   habits fade. A strong habit never lifts a weak match above a much better one. Counts stay on
   this phone, are never in `config.export`, and are cleared when you turn off Settings → **Search**
   → **Rank by what you open**. [Certain] the scoring is unit-tested. [Guessing] Not tested on a
   phone yet.
10. **Phone settings.** Type two or more letters of a settings page or a word for it, such as
   `wifi`, `bluetooth`, `hotspot`, `dnd`, `night light`, `storage` or `dev`, and up to three
   **Settings: …** rows offer that screen of your phone's Settings app. Rows for screens your phone
   doesn't have are hidden. Nothing changes until you tap. Settings → **Search** → **Phone settings
   pages** turns it off. Borrowed from Sesame. [Certain] the word list and matching are
   unit-tested. [Guessing] Not tested on a phone yet.
11. **Your own shortcuts.** Settings → **Search** → **Your shortcuts** saves a name and a link
   (`https://`, `http://`, `mailto:`, `tel:`, `sms:`, `geo:` or `market://`). Typing the name in
   the drawer shows a **↗** row that opens the link. A link with `%s` takes the words after the name:
   `yt` with `https://m.youtube.com/results?search_query=%s` turns `yt cats` into a YouTube search.
   Links that could start hidden app parts or read files (`intent:`, `file:`, `content:`) are
   refused. Borrowed from Sesame. [Certain] checks and matching are unit-tested. [Guessing] Not
   tested on a phone yet.

![App drawer](screenshots/07-drawer.png)
*Placeholder: Personal / Island tabs.*

### Share to fleet apps

The system share sheet can offer **VictorSMS**, **Victorious Browser**,
**File Manager**, and **DroidCommand AI** — only when that package is
installed **and** its signing certificate matches a pin.

- DroidCommand AI’s debug cert is pre-pinned.
- VictorSMS / Browser / File Manager have empty fleet pins today. They
  stay hidden until you tap Settings → **Trust installed fleet share
  apps** (records the certs currently on the phone) or a pin lands in
  `apps.yml`.
- Sharing Shortcuts (API 25+) and ChooserTargets (API 23–29) both use
  that same allow-list. Unverified packages are never offered.
- What gets passed on is a fresh share: the shared text (text, subject,
  HTML, title) and files from other apps. VictorLaunch's own data and
  `file://` paths are left out, and anything that isn't a share is
  ignored, because any app can open this screen.

[Certain] the allow-list has unit tests. [Guessing] the system share
sheet on a phone.

### Fleet status widgets

All VictorLaunch widgets are rounded cards in your fleet theme's tile colour and opacity. On
Android 12 and later the widget picker shows a preview and a one-line description of each, and
they open at a sensible size (2×1, or 3×1 for Fleet health and Mesh / VPN) and resize down to
small.

Long-press the home wallpaper (or the system widget picker) and add:

- **Fleet mesh / VPN**
- **Fleet browser**
- **Fleet messaging** (VictorSMS)
- **Fleet health** (paired-node count + worst tile)

They read the same `node.status.get` pull as the status tray (controller
only, 15 s). Fresh ≤30 s, stale ≤5 min, older pulls are dropped. The
in-process Home pull is the reliable 15 s path; the widget alarm is
best-effort ([Likely] OEMs throttle `setRepeating` under 15 minutes).
Tap a widget to open VictorLaunch. [Guessing] on a phone — not
device-tested.

### Fleet app long-press

Long-press a fleet app (Mesh, Mango, Victorious Browser, VictorSMS, and the other known fleet packages) for extra actions. These use only **public** intents and shortcuts the app itself publishes:

- **Open** and **App info** are always offered (safe, no extra permissions).
- VictorSMS: **Compose SMS** via the public `ACTION_SENDTO` / `smsto:` intent, unless the app already publishes a Compose shortcut, and **Open dialer** via the public `ACTION_DIAL`, which opens VictorSMS's keypad and dials nothing by itself.
- Victorious Browser: **Open new tab** via public `ACTION_VIEW` / `https://`, unless a similar shortcut exists.
- **Mesh VPN on** / **Mesh VPN off** (Victorious Mesh, `com.victorious.mesh`): shown only if the app publishes static shortcuts `mesh_connect` / `mesh_disconnect`, or if `PackageManager` can resolve `com.victorious.mesh.action.MESH_CONNECT` / `MESH_DISCONNECT` (preferred component `com.victorious.mesh/com.tailscale.ipn.launch.MeshControlActivity`; falls back to whatever exported activity resolves). Shortcuts win when both exist. Mesh shows its own confirm; the first connect may show Android's VPN prompt. Hidden while Mesh has not shipped those contracts.
- **Router VPN on** / **Router VPN off** (VictorMango, `com.victorious.mango`): same rule for shortcuts `vpn_on` / `vpn_off`, else `com.victorious.mango.action.VPN_ON` / `VPN_OFF` on `.VpnToggleActivity` when that resolves. If only `VPN_TOGGLE` resolves, a single **Router VPN on/off** item is shown. Distinct from Mesh. VictorMango confirms in its own UI. Hidden until Mango ships the contract.
- Other fleet apps still only get Open, App info, and whatever shortcuts they publish. No new permissions; VictorLaunch never toggles silently and does not expose this on the external-node bridge.

### Fleet dashboard

Tap **Fleet** (the hub icon) on the row above the dock. It opens full screen over home; **Back to home** or the Back gesture closes it. It used to be the page left of home; that page is now the widget page. A **Jump to a page** gesture that pointed at the old Fleet page opens this screen instead.

### Buttons on home

- **Top bar:** status pills on the left (the network chip first), then **Network Monitor**, **Island**, **Settings** and **More**. **More** holds **Developer panel**, **Mods**, **My modules** and **Help**. Island and Developer panel hide where they would elsewhere (Island hidden, Safe Mode).
- **Above the dock:** the Space button (**Personal** ▾), page dots, **Fleet** and **Edit home** (pencil). Tap the dots for page overview, long-press them to switch Space; TalkBack reads them as the page line ("Home 2 of 3 · tap for pages"). **Edit home** offers **Add widget** and **Pages**, and respects **Lock home layout**. On the trackpad page a **Back to home** button shows too.
- Every button uses the Settings card look: a solid dark fill with a thin accent edge, 40 to 44 dp tall. [Guessing] Not tested on a phone yet.

### Widget page

Swipe right from the first home page (its page dot is the hollow one; **Home** at the top goes back). The page starts empty. Under **Suggested for you** each fleet widget whose app is installed has an **Add** button: Pyra Claw dashboard, VictorLinux PC (from Victorious Browser), DroidCommand AI, Router VPN, Security status, VictorBots (its own Ask widget) and DroidCommand status (DroidCommand's own one-line status widget). **Add any widget** opens the widget list, so any Android widget can go here too.

- Widgets stack full width, top to bottom, each under its name. Each one's **⋮** menu offers **Taller**, **Shorter**, **Move up**, **Move down** and **Remove**. Up to 20 widgets.
- The first time you add a widget from an app, Android may ask whether VictorLaunch may create widgets. No new permission is involved.
- Each Space (Personal, Developer) has its own widget page. **Lock home layout** also locks this page.
- **Security status** is a VictorLaunch widget: whether a screen lock is set, whether Island is set up, and how many apps are locked in VictorLaunch. A tap opens the Device screen.

For each known fleet app it shows:

- installed or not, the version on the device, and **Update available** when a previously loaded local `fleet-manifest.json` is newer
- **Running** only if you have granted usage access (Settings → Grant usage access). Otherwise it says usage access is needed and does not invent a running state
- Mesh / VPN / Browser / Messaging tiles from the same `node.status.get` tray as the status strip (fresh under 30s, stale under 5 minutes, dropped after that; pulled every 15s)

Tap an installed app to launch it. **Install…** / **Update…** opens the fleet install screen. Each fleet app row, on the Fleet page and on Install / Update, has a **⋮** menu with **Open on GitHub**, which opens that app's repo page in your browser (a private repo's page opens only while you're signed in to GitHub). Fleet apps that the feed has no download for yet are listed under **Coming soon**, with the same menu. The last feed or manifest is remembered so the dashboard can compare versions; the feed is read only when you open Install / Update.

The **Mesh** and **VPN** tiles are tappable when the matching on/off (or toggle) contract resolves. Mesh tile actions go to Victorious Mesh (**Mesh VPN on/off**). VPN tile actions go to the router app that owns router controls: Victorious Mesh's router dashboard when it publishes **Router VPN on/off** (shortcuts `router_vpn_on` / `router_vpn_off`, or actions `com.victorious.mesh.action.ROUTER_VPN_ON` / `ROUTER_VPN_OFF` on `com.tailscale.ipn.launch.RouterVpnActivity`), otherwise VictorMango. A tap opens a short menu of the actions that resolved (it does not silently flip anything). If Mesh or Mango is missing or has not published the shortcuts/intents yet, the tile stays status-only and is not clickable.

### Status tray

Tiles: **Network** (this phone’s radio, from the local monitor), **Mesh**, **VPN**, **Browser proxy**, **VictorSMS**, **Paired-node count**.

| Age of a snapshot | What you see |
|---|---|
| 0–30 seconds | Current |
| 30 seconds–5 minutes | Same row, marked **stale** |
| Older than 5 minutes | Row dropped |

Pull interval: 15 seconds, controller only. Empty / unknown tiles mean “we have no snapshot”, not “everything is fine”.

![Status tray](screenshots/08-status-tray.png)
*Placeholder: five tiles; some “no data”, none showing invented OK.*

### Low battery alert (optional, off by default)

Settings → **Power tools** → **Low battery alert**. Turn on **Remind me when
battery is low** and pick a level from **2% to 14%** (5% until you change it)
with the slider or the −1% and +1% buttons. On Android 13 or newer, Android
asks once whether VictorLaunch may send notifications; if you say no, the
switch stays off, and a line with **Open notification settings** shows if
notifications are blocked later.

- One alert, *Battery at N%*, when the battery reaches your level while not
  charging. It stays quiet as the battery keeps dropping.
- Plugging in removes the alert and arms it again. So does the battery
  climbing 3 points above your level, in case it charged while VictorLaunch
  was not running. A new level also arms it again.
- Tap the alert to open Android's battery screen.

How it watches: there is no foreground service and no always-on notification.
While VictorLaunch runs (as the Home app it usually does), it hears every
battery change and alerts right away. If Android closed it, a WorkManager check
runs about every 15 minutes, so the alert can come a few minutes late, and
later in Doze while the screen is off. If you turn it on when the battery is
already at or under your level, the alert shows at once. [Certain] the
once-per-drain rules are unit-tested. [Guessing] Not tested on a phone yet.

### Network Monitor (optional, off by default)

Home → **cell-tower icon**, or Settings → **Network Monitor**. Everything stays **off** until you enable it and grant **phone state** + **fine location**. Backup import cannot turn it on. History and cell IDs stay on this phone. There is no telemetry, and this feature does not use `INTERNET`. Nothing here was tested on a device.

**This is not a universal IMSI-catcher detector.** An unexpected drop to 2G/GSM is a *heuristic* that can also be rural coverage, a carrier fallback, or airplane-mode recovery.

#### What it monitors

On Android 12+ it registers a `TelephonyCallback` (display info, signal, cell info, service state, data state). Older APIs use `PhoneStateListener`. It records:

- RAT: 5G NR, NR-NSA, LTE / LTE-CA, 3G, 2G/GSM
- RSRP / RSRQ / SINR when the serving cell reports them
- Serving cell ID (MCC-MNC-CID / NCI) — not IMSI/IMEI
- Registered / data-connection state

#### Alerts

| Alert | Meaning |
|---|---|
| `unexpected_2g` | Was 3G+ and landed on 2G/GSM. Treat as suspicious, not proof. |
| `downgrade` | Generation dropped (NR→LTE, LTE→3G, …) without landing on 2G. |
| `sudden_cell_change` | Serving cell ID changed while RSRP was still usable. Handover is often normal. |
| `signal_drop` | RSRP fell by 12 dB or more between samples. |

The home-screen **Network** tile is **this phone**, not a scrape of Mesh/VPN. `node.status.get` includes a `network` domain. Paired controllers can also call **`network.status`** for the richer JSON (RAT, signal, last alerts, limits).

#### Prevent drops — non-root

A normal app **cannot** lock the preferred network type. Android 12+ `TelephonyManager.setAllowedNetworkTypesForReason` needs `MODIFY_PHONE_STATE` (shell/root via Shizuku, or a carrier privilege).

Without Shizuku:

1. **Open Allow 2G / operator settings** — SIM / network-operator screen. Flip **Allow 2G** off if the OEM shows it (Pixel/AOSP Android 14+; many OEMs hide or rename it).
2. **Preferred network / wireless settings** — set LTE/NR preferred if the OEM exposes it.
3. **Sticky-network hint:** stay on LTE/NR when the carrier allows it. Do not roam onto GSM “for coverage” on a phone you care about.
4. **Wi-Fi fallback:** if you see 2G, turn Wi-Fi on and use it instead of the fake-looking cell.

#### Prevent drops — root / Shizuku

When the monitor is on **and** Shizuku is ready:

- **Block 2G** writes `settings put global allowed_2g 0` and `enable_2g 0`, then tries `setAllowedNetworkTypesForReason`.
- **Lock LTE/NR only** uses bitmask LTE+LTE_CA+NR and `preferred_network_mode=23` (`NT_MODE_NR_LTE` on AOSP). **Samsung and other OEMs use different integers** — the modem may ignore this.
- **Auto-recover** (optional) toggles airplane mode via `cmd connectivity airplane-mode` (falling back to writing the setting only if that command fails; the result then says the radios may not restart) when a drop or 2G alert fires, with a 60s cooldown and at most 3 attempts per 10 minutes. It **drops the current call**.
  The old third step, sending the `AIRPLANE_MODE` broadcast, is gone: Android refuses it from Shizuku (uid 2000) with a SecurityException.
- **Toggle radio now** does the same recover once, after confirm.

**Cell/band lock is not written.** Qualcomm NV / `at+qnwlock` / Samsung debug are modem-specific and easy to brick. The command builder refuses to run them.

#### Per-device limits

- No SIM / Wi-Fi-only tablet: RAT stays `none`.
- Location toggle off: cell ID and some signal fields are missing even with the permission granted.
- Dual-SIM: this build reads the default data subscription only.
- MVNOs and OEM “smart 5G” switches can downgrade without a fake BTS.
- `preferred_network_mode` and Allow 2G are **not** the same across Pixel, Samsung, Xiaomi, and carrier-branded firmware.

![Network Monitor](screenshots/15-network.png)
*Placeholder: enable switch, current RAT, alert list, lock toggles.*

### Shizuku-powered freeze, hide, force-stop

When Shizuku is **enabled, bound, and permitted**:

- **Hide** in Lockdown also runs `pm disable-user --user <id>` (system hide, not just the drawer filter).
- **Freeze / Unfreeze** run `pm suspend` / `pm unsuspend` (personal profile, plus Island freeze when a work profile exists).
- **Force stop** runs `am force-stop --user <id>`.
- **Grant usage access** runs `appops set … GET_USAGE_STATS allow`.
- Island **clone / freeze / pause / offline** prefer these shell calls, then fall back to DevicePolicyManager if Shizuku is off. Offline with Shizuku freezes work-profile packages and enables Quiet mode.
- **Create Island via Shizuku** runs `pm create-user --managed` so you can get a work profile **without** being device owner. That user is not automatically a VictorLaunch profile-owner; DPM clone/freeze still needs the provisioning flow.

The first tap after enabling Shizuku may say the UserService is still binding. Tap again. If Shizuku is off, those buttons tell you so. They do not pretend it worked.

### Island: clone, freeze, unfreeze, hide, offline, lockdown

Open the **Island screen** (home briefcase, Settings → Open Island screen, or drawer → Manage Island).

- **Clone** asks the work-profile copy (profile owner) to `installExistingPackage`.
- **Freeze / unfreeze** uses `setPackagesSuspended` (or Shizuku `pm suspend` when enabled).
- **Hide / unhide** uses `setApplicationHidden`.
- **Pause / resume** uses `UserManager.requestQuietModeEnabled` (Shizuku first).
- **Offline / private** applies the public DPM restriction set plus Quiet mode. It does not drop packets. With Shizuku it also freezes work-profile packages.
- **Lockdown** freezes every listed Island app and pauses the profile. Confirm is required. Lift lockdown unfreezes and resumes.
- **Remove work profile** calls `wipeData` only after an in-app confirm. Without confirm the call is a no-op.

These calls no-op if there is no work profile yet. [Certain] wipe and lockdown refuse without `confirmed=true` (unit-tested). [Guessing] cross-profile broadcasts and Quiet mode on a phone — not device-tested.

![Island actions](screenshots/09-island-actions.png)
*Placeholder: clone / freeze controls.*

### Guest mode

Settings → **Privacy & security** → **Guest mode**: tick the apps a guest may use, then **Start
guest mode**. Home then shows only those apps, opened with a tap. There are no long-press menus,
no drawer, Settings, widgets, gestures or fleet tray, and Back stays put. Tap **Leave** and use your
fingerprint or PIN to come back to your normal home. A locked app still asks first.

It needs a screen lock (PIN, pattern or fingerprint) so only you can leave; without one it won't
start. It is a launcher view, not a separate Android user: allowed apps keep their own data,
notifications still show, the notification shade and Android's own Settings tile stay as they are,
and DroidCommand can still open apps through the bridge. For a real separate space, use the Island
work profile. [Certain] what guests see and the start checks are unit-tested. [Guessing] Not tested
on a phone yet.

### Lockdown

Settings → **Lockdown** lists your apps with two switches each. Type in **Find an app** to reach
any app; apps you hid or locked are listed first.

- **Hide** keeps the app out of the drawer, home and search. It stays installed and works as
  usual; switch it off to bring it back.
- **Lock** asks for BiometricPrompt (fingerprint, face or the device PIN) before the app opens.
  You can also lock or unlock any app from its long-press menu in the drawer: **Lock app** or
  **Unlock app** (unlocking asks for your fingerprint or PIN first).
  A locked app asks for biometrics however it is opened from VictorLaunch: a tap, a home gesture, an icon swipe or a headset button. A headset button while another app is in front doesn't open a locked app (the prompt can't show there); a note says so. A controller's `app.launch` of a locked app gets a `permission` error. A locked app's long-press menu shows no app shortcuts, fleet actions or notification previews, and its shortcuts are left out of drawer search, since each would open the app without the prompt.
- **⋮** holds the Shizuku actions (freeze, unfreeze, disable or enable system-wide, force stop)
  and, with a work profile, Island clone, freeze and thaw. Each runs only when you tap it.
- An app that is hidden or locked but no longer launchable, for example one disabled system-wide,
  stays in the list marked "Not launchable now", so you can enable it again from ⋮.
- **Lock Island tab** asks for BiometricPrompt before that tab.
- Taking a lock off (an app's **Lock** switch, **Lock Island tab**, **Unlock folder**) asks for biometrics first, so someone holding the phone can't switch the locks off in Settings. Turning a lock on doesn't ask.
- **Locked folders.** Long-press a home folder and pick **Lock folder**. It then shows "Locked" and asks for biometrics before it opens, and in swipe mode before its first app opens. **Unlock folder** asks for biometrics too. Until 2026-12-22 this line said folders could be locked, but nothing set or checked the lock.

Until 2026-12-22, **Hide** also disabled the app system-wide when Shizuku was on, which made it
vanish from the list. Hide is now drawer-only; disabling is its own ⋮ item. [Certain] list
building is unit-tested. [Guessing] Not tried on a phone yet.

### Backup

1. **Export to file…** writes launcher preferences (dock, workspace, hidden/locked apps, grid, Island-tab lock, your own drawer tabs, per-app icon and name edits, icon swipe actions, home gestures and headset triggers, your own search shortcuts, your drawer category picks, and the dock, icon, label, drawer and page settings from **Dock & icons**) through the system file picker (SAF). **Share export…** still offers the share sheet. `externalControlEnabled` is always written `false`. The GitHub token, any VirusTotal API key, and other secrets are never included.
2. **Import** opens a file, **dry-runs**, and shows a **preview diff** of what would change. You must confirm. Applying still forces external control **off** and cannot turn on remote.command, the controller kill switch, Mods, or Network Monitor. A damaged or hand-edited file does not reach the home screen as-is: home items outside pages 0 to 31, cells 0 to 11 or sizes 1 to 6 are left out, entries that are not app names are skipped, the dock keeps its first 10 apps, grid columns are held to 3 to 6, drawer tabs are kept to 20 with titles up to 30 characters, gestures keep only the actions the gesture screen offers, search shortcuts are checked like the editor checks them, category picks keep only known categories, and look settings are held to their slider ranges. A file without one of these parts leaves yours as it is. With **merge**, your own icon edits, swipe actions, gestures, shortcuts and category picks win over the file's, and your home look stays as it is. A file never locks or unlocks your home layout. A search shortcut whose link holds a key or token (for example `api_key=`) is left out of the export. The preview lists everything that was left out.
3. **Automatic backups.** VictorLaunch keeps its last 5 backups in its own private storage: one a day (made when home comes to the front and the last daily one is a day old) and one just before every import or restore, so an import can be undone. Settings → **Backup** → **Restore an automatic backup…** lists them by date and reason; tapping one shows the same preview diff and asks you to confirm. A restore replaces what the backup holds (it doesn't keep your newer changes the way an import's skip does). They are written by the same export as **Export to file**, so the same secret checks apply, and they never leave the phone: they aren't on shared storage and aren't in Android's cloud backup. [Certain] naming, keeping 5 and the daily check are unit-tested. [Guessing] Not tested on a phone yet.
4. **Full backup (zip).** **Back up everything to a zip…** saves one zip file wherever you pick (system file picker). It holds `manifest.json`, `launcher.json` (the same file as **Export to file**, with the same secret checks), `settings.json` and `widgets.json`. The settings it carries are a fixed list: theme, icon style and pack, theme schedule, the search switches and web search engine, swipe folders, At a glance, Add new apps to home, pinned share targets, default app store, and the low battery alert level once that feature is in (PR #179). It never holds the GitHub token, the VirusTotal key, the pairing record or the node id, and none of the switches that need their own confirm or permission (external control, controller full control, Shizuku, root shell, Mods, Network Monitor, notification badges, contacts and calendar search, guest mode, per-app settings, the low battery alert switch itself). `widgets.json` lists each widget's app and the look you gave it.
   **Restore from a zip…** reads the file without changing anything and shows a preview: a warning that your layout will be replaced, the layout diff, each setting that changes, and the widgets. Nothing changes until you tap **Replace and restore**. A widget comes back with its look only when this phone still holds the same widget for the same app; Android gives every widget a fresh id on another phone or after a reinstall, and only you can add one, so those widgets are taken off home and the preview names their apps so you can add them again. Before a restore, VictorLaunch keeps a zip of what you have now in its private storage (the last 3) and a JSON copy in the automatic backups, and **Undo the last zip restore…** puts it back with the same preview. A zip that isn't a VictorLaunch backup, was made by a newer version, holds a file over 4 MB, or holds a token is refused; unknown files and settings inside it are skipped and listed. [Certain] the zip format, the settings list, the refusals and the widget matching are unit-tested (`FullBackupTest`). [Guessing] Not tested on a phone yet.
5. **Fleet bundle** (macros, other apps, wrapping key) is the controller’s job. VictorLaunch may *ask* DroidCommand AI to export or import that bundle. It never stores the wrapping key.

Fields with forbidden names (`password`, `token`, `secret`, Twilio fields, …) and values shaped like a GitHub token or a private key refuse the file instead of stripping them. App names and titles you typed don't count, so 1Password in your dock or a folder called "Secret" back up fine.

![Backup](screenshots/11-backup.png)
*Placeholder: export / dry-run confirm dialog.*

### Install / Update fleet apps

Settings → **Install / Update fleet apps**.

To take an app off the list, tap **⋮** on its row → **Remove from this list**. On the Fleet page,
the **Get more fleet apps** and **Coming soon** cards have **Edit list**, with **Remove** beside each app. A removed app
leaves both lists; the feed itself is not changed. **Refresh list (N removed)** brings every removed
app back (on Install / Update it also reads the feed again). [Certain] the list logic is
unit-tested (`FleetListHidesTest`). [Guessing] Not tested on a phone yet. Removed apps are not in
backup files yet.

1. Opening the screen reads the live fleet feed,
   `https://victorious93.github.io/fleet-manifest/fleet-manifest.json`
   (`schemaVersion` 1 from Victorious93/fleet-manifest). **Check for
   updates** reads it again. If the phone is offline, the last feed is
   shown.
2. Each row shows the feed's version and the installed one. Rows whose
   signer is not pinned in VictorLaunch stay **UNTRUSTED** and will not
   install. All 16 apps in the feed are pinned (signers read from each
   release APK on 2026-12-21).
3. The first time, Android asks you to allow installs from VictorLaunch:
   tap **Allow installs from VictorLaunch** and turn it on.
4. Tap **Install** or **Update**. VictorLaunch downloads the APK for your
   phone's processor (or the universal one) from that app's own
   `github.com/Victorious93/<repo>/releases`, refuses any other site,
   checks the file's SHA-256 against the feed, its signer against the
   pin, and that it is the app the row names (several fleet apps share a
   signing key, so the signer alone doesn't prove which app it is), then
   installs it for the package the row names and no other. If the feed
   is older than the release (for example the rolling `debug-latest`
   build), the checksum won't match and nothing is installed until the
   feed refreshes.
   The download and install run as a background job, so they keep going
   when you leave the screen or the phone locks. A notification shows the
   progress (with **Cancel**) and how it ended. Network drops are retried
   up to 3 times; a checksum, signer or package mismatch is never retried.
   How it installs, first that works:
   - **Shizuku** (Settings → Shizuku on and permission granted): `pm install`
     as the Shizuku user, no prompt. VictorLaunch is recorded as the installer.
   - **Root** (Dev panel → Allow root): `su` + `pm install`, no prompt.
   - **Android 12+ without those**: the system installer is asked to skip the
     prompt. Android only agrees for an update of an app VictorLaunch
     installed before and whose new build targets a recent enough Android
     version.
   - **Otherwise** (first installs, Android 11 and older): Android must ask.
     On the home screen the confirm sheet opens right away; anywhere else you
     get a **Tap to finish installing** notification, and the row shows
     **Finish**.
   **Install without asking** on this screen turns the Shizuku and root routes
   off when you'd rather confirm each install. It changes nothing until you
   have turned Shizuku or root on. [Guessing] not tested on a phone yet.
5. **From a file…** and **Load local manifest** still work without a
   connection: pick a `fleet-manifest.json` and then the APK.
6. **On this phone, not in the feed** lists fleet apps you have installed that the feed has no
   release for (for example Victorious Browser, VictorBots or ShizukuV), so they aren't missing from the
   list. VictorLaunch can't check or install updates for those until the feed lists them.
7. **No build yet** lists the fleet apps that are neither on this phone nor in the feed, such as
   VictorBots, Victorious Browser and Victorious Flash, each with a **Repo** button. They show as
   Coming soon on the Fleet page too, and become installable here once their repo publishes a
   GitHub release with an APK (publishing a release is yours to do).
8. Your standalone apps (MatchVictorious, VictoryPed, Akbar Academy) never show here or on the
   Fleet page, even if an older saved copy of the feed still lists them.

See `docs/fleet-manifest.md`. [Certain] the parser and pin checks have
unit tests, and so do the download rules (own repo only, https,
checksum, signer and package name). [Guessing] Downloading and installing on a phone
are not device-tested yet.

![Fleet install](screenshots/12-fleet-stub.png)
*Placeholder: manifest rows with Install / Update.*

### Help

Settings → Help (or the `?` on home) shows this manual from app assets.

---

## Device widgets

Settings → **Device widgets**, or add the **Device info**, **Root status**, or **CPU, RAM and battery** widgets to the home screen. They refresh about once a minute and when you tap Refresh.

**PC keyboard & mouse widget.** Add it from the widget picker. With Victorious Keyboard installed,
a tap opens the keyboard's **Bluetooth keyboard and mouse** screen, where the phone types and acts
as a touchpad for a PC or another phone over Bluetooth, with no root and no cable. A keyboard
version without that screen opens its **USB keyboard and mouse** screen instead (that mode needs
root and a USB cable; see the keyboard's own guide). Without the keyboard, the widget says so and a
tap opens fleet Install / Update. VictorLaunch does no input work itself and needs no new permission
for this. The widget refreshes whenever home comes back.

**Network Monitor tile.** Edit your Quick Settings and add **Network Monitor**. A tap turns the
monitor off, or on if you have already allowed phone and location access; otherwise it opens
Network Monitor so Android can ask. The tile's subtitle shows Off, Waiting or the network type.

**Network Monitor widget.** Shows the network type (for example **4G LTE**), the signal in dBm
with a rough word (strong, good, weak, very weak), and the latest alert from the last 30 minutes
or the cell ID. Red means no service or an unexpected 2G alert; amber means another recent alert
or a reading older than 5 minutes. It shows only what Network Monitor already read: while the
monitor is off it says **Monitor is off**. Tap it to open Network Monitor. It updates when the
monitor takes a new reading, not on a timer.

Root status is inferred from Magisk / KernelSU / APatch packages and well-known file paths. `su` is not started unless Dev panel → **Allow root** is on and you tap **Refresh now** on that screen.

---

## GitHub widgets

Settings → **GitHub widgets**. Paste a fine-grained personal access token (Pull requests, Actions, and Contents read on the repos you care about) and add `owner/repo` slugs. Then add the **GitHub pull requests**, **GitHub Actions**, or **GitHub releases** widget to the home screen.

Widgets refresh at least every 15 minutes and when you tap **Refresh**. Rate limits and errors are shown on the widget. The token never appears in a launcher backup.

---

## Permissions and why

VictorLaunch requests `INTERNET` for GitHub home-screen widgets
(`https://api.github.com`) and for URL Tools (`virustotal.com`, `is.gd`,
and a user-supplied URL only when you tap Expand). There is no telemetry.

| Permission | Why |
|---|---|
| `QUERY_ALL_PACKAGES` | A home app has to see every launchable activity, including ones without a Play-visible launcher filter. |
| `USE_BIOMETRIC` / `USE_FINGERPRINT` | Lock apps, folders, and the Island tab. |
| `PACKAGE_USAGE_STATS` (special) | Only for `running.list` on the bridge. If you never grant it in system Settings, that op returns `permission` / `not_available`. Nothing else breaks. |
| `BIND_DEVICE_ADMIN` (on the admin receiver) | Required so Android can make VictorLaunch the profile owner of the Island work profile. |
| Exported `BRIDGE` service | So the controller (and other paired nodes) can send newline-delimited JSON. Callers are authorized by **package + cert**, not by a payload field. |
| `ShizukuProvider` (`INTERACT_ACROSS_USERS_FULL` on the provider) | Lets the stock (or future embedded) Shizuku server hand us a binder. No extra runtime permission dialog from Android itself; Shizuku has its own grant prompt. |
| `REQUEST_INSTALL_PACKAGES` | LSPatch patched-APK install **and** fleet Install/Update. Android still shows the system confirm sheet. Unknown-sources must be allowed for this app. |
| `READ_PHONE_STATE` | Network Monitor RAT / data state. Runtime-granted. Off until you enable the monitor. |
| `ACCESS_FINE_LOCATION` / `ACCESS_COARSE_LOCATION` | Serving-cell ID and some signal fields. Runtime-granted. Cell info is blocked by the OS without this. |
| `INTERNET` | Fleet Install / Update (feed, release APKs, and icons of apps you haven't installed from `raw.githubusercontent.com/Victorious93/…`), GitHub widgets (`https://api.github.com`) and URL Tools (`https://www.virustotal.com` / `https://is.gd` on an explicit tap; unshorten follows the user-supplied URL's hosts only when you tap Expand). Tokens and API keys are in EncryptedSharedPreferences and are not exported. |
| `POST_NOTIFICATIONS` | Android 13+: the low battery alert and the Island inactivity wipe warnings. Asked only after you turn one of them on. |
| `BIND_NOTIFICATION_LISTENER_SERVICE` (on the listener service) | Opt-in notification badges and long-press previews. The OS only binds this after you grant Notification access. Content is not logged or exported. |

Wallpaper is shown with `windowShowWallpaper`. VictorLaunch does not need `SET_WALLPAPER` to display the current wallpaper.

---

## Fleet integration

- **Inbound action:** `com.victorious.launch.action.BRIDGE` (Messenger, `what=1` request / `2` response).
- **Envelope:** v1.1 flat fields. See `docs/external-node.md`.
- **Always-on reads (when the caller is paired):** `capabilities.get`, `node.status.get`, `network.status`, `fleet.list`, `fleet.actions.list`, `layout.get`, `installed.list`, `running.list`.
- **Own settings:** `config.export` / `config.import` with `remoteAllowed: false`. Import `requiresConfirm: true` and supports `dryRun`.
- **Actions (pinned debug controller):** `app.launch`, `layout.set`, `panel.open` run with **no confirmation** while Settings → **Allow controller full control** is on (default ON). Victorious chose this; it **deviates** from the fleet rule that destructive ops stay gated. Turn the kill switch **off** to revoke it. Package+cert, replay/nonce/ttl, and an audit log still apply.
- **Actions (every other peer):** those ops run only if **Allow other peers** is on (default **off**). `layout.set` still needs on-device confirmation. Backup import cannot turn this on.
- **Opening a fleet action:** `fleet.action.open` opens one action from `fleet.actions.list` (the same items as the fleet apps' long-press menus) only after you tap **Allow** on the phone, whoever asks, DroidCommand included. Mesh and router VPN switches are never opened this way. [Certain] bridge tests cover allow, deny, locked apps, VPN switches and dry runs. [Guessing] Not tried with DroidCommand on a phone yet.
- **Status consumer:** `node.status.get` to **controller** every 15s.
- **Status producer:** this process’s `node_health` plus `network` when the monitor is enabled. No scraping of other packages. `network.status` is the richer on-device radio JSON.

Generic `remote.command` / other-peer external control is never auto-enabled, including after backup import. The controller kill switch is also not set by backup.

### Fleet apps working together

When a fleet app does a job VictorLaunch also does, the fleet app takes it over. The Fleet page's **Working together** card shows who handles each one right now.

- **Ask DroidCommand:** with a DroidCommand whose signature matches the pin installed, the assistant button on the home search bar and in the drawer opens **Ask DroidCommand**. In the drawer, it starts with what you typed. Tap **Ask**: DroidCommand shows its own Allow or Deny screen, answers with the model you set up there, and the answer comes back to VictorLaunch with **Copy**. Nothing is sent before you tap Ask and then Allow. VictorLaunch has no AI code, key or network access for this, and this path never runs tools or commands. Without a pinned DroidCommand, the button opens the phone's own assistant as before.
- **Ask DroidCommand about an app:** with that pinned DroidCommand installed, an app's long-press menu has **Ask DroidCommand about this app**. It opens the same Ask DroidCommand card with a question already filled in, naming only the app and its package, so you can read or change it before you tap **Ask**. Locked apps don't show it.
- **DroidCommand Notes:** type "notes" or "memo" in drawer search to open DroidCommand's Notes screen.
- **Web search:** a pinned Victorious Browser takes "Search the web". It has no release pin yet, so until you pin its signature it stays on your default browser.
- **Root modules:** with VictorRoot installed, My modules shows **Manage in VictorRoot**.
- **PC keyboard & mouse, Mesh VPN:** already handed to Victorious Keyboard and Victorious Mesh.
- **Router controls:** not tied to one app. A pinned Victorious Mesh with its router dashboard takes them first, then VictorMango. The Fleet page's VPN tile menu shows that app's **Router VPN on/off**, and **Open router controls** when the app declares it.

[Certain] Unit tests cover the owner table and DroidCommand's request and answer format. [Guessing] Not tried on a phone with DroidCommand yet.

---

## Troubleshooting and FAQ

**The tray is empty.**  
Pair DroidCommand AI. If it is installed but its bridge is not exported (skeleton controller), you will see “unreachable”. That is honest.

**Home still opens another launcher.**  
Default-home settings → VictorLaunch. Some OEMs hide this under Apps → Default apps.

**Apps missing from the drawer.**  
They may be hidden in Lockdown, or `QUERY_ALL_PACKAGES` was stripped by the OS. Reinstall. Work-profile apps only show on the Island tab.

**Island tab is empty.**  
Create the work profile, or Resume if it is paused (Quiet mode). Unlock the tab if it is locked.

**Tapping an Island app does nothing.**  
Fixed on 2026-12-24: the tap now shows a prompt or a message (see "Opening Island apps"). If you
see **didn't open**, export the logcat from the Dev panel and look for `VictorLaunch/Launch`.

**Clone / freeze did nothing.**  
Those DevicePolicyManager calls run as **profile owner** in the work profile. Until provisioning finishes, the buttons only send a request.

**How do I remove the work profile?**  
Island screen → **Remove work profile…** → confirm. That is the only in-app wipe path; it will not run without that tap. You can also use Android **Settings → Accounts / Users → Work → Remove work profile**. Either way deletes the Island user and its cloned apps. VictorLaunch in the personal profile stays.

**Biometric prompt never appears.**  
The device has no enrolled biometric or PIN. The lock then fails open so you are not locked out of your own phone. Enroll a credential in Android Settings.

**I need to uninstall.**  
If Island exists, remove the work profile first, then uninstall `com.victorious.launch`. Android will refuse to uninstall a profile-owner admin until the profile is gone.

**Can I turn on external control?**  
The pinned debug controller already has it (kill switch ON by default). For any other peer: yes, explicitly, under **Allow other peers**. A backup cannot turn either of those on for you.

**How do I revoke the controller?**  
Settings → **Allow controller full control** → off. Package+cert pairing and status pulls still work; action ops from the controller then follow the other-peer rules.

**Shizuku says waiting for binder.**  
The stock Shizuku server is not running. Start it (wireless debugging, adb, or root), then return. Enabling the VictorLaunch toggle does nothing by itself.

**Force-stop / system hide did nothing.**  
Shizuku is off, the permission was denied, or the UserService failed to bind. The drawer hide still applies locally.

**Mods buttons say enable first.**  
Master switch **and** that tool’s switch must both be on. They default off and are not set by backup import.

**Open stock LSPosed / LSPatch / Geto / MMRL does nothing.**  
The stock GPLv3 app is not installed. This APK is a client + skeleton, not a full embed.

**Install patched APK never appears.**  
Allow unknown sources for VictorLaunch (Mods → Unknown-sources permission), then pick an APK. The system installer must still be confirmed. The rewriter is not in this APK.

**Geto grant failed.**  
Enable Shizuku, grant its permission, and install `com.android.geto`. Root or ADB can `pm grant WRITE_SECURE_SETTINGS`; a normal app cannot.

**Network tile says off / no data.**  
The small **Network** chip at the top left of Home is separate: it follows this phone's connection and reads **Network Wi-Fi**, **Network Mobile**, **Network Ethernet**, **Network VPN** (or **Wi-Fi + VPN**), **Network offline**, or **· no internet** when the connection has no working internet. It updates as the connection changes and does not depend on Network Monitor, so Wi-Fi with airplane mode on reads **Network Wi-Fi**.
  
Enable Network Monitor and grant phone + location. Turn the system location toggle on. Wi-Fi-only devices have no serving cell.

**Block 2G / LTE lock did nothing.**  
A normal app cannot change that. Enable Shizuku (or root), tap **Apply lock now**, and still expect OEM ignore. Use the system Allow 2G screen as the fallback.

**Is unexpected 2G an IMSI catcher?**  
No claim. It is a heuristic. Rural GSM, carrier fallback, and a fake BTS can look the same from these APIs.

---

## Privacy

- `INTERNET` is used by fleet Install / Update (the feed, release APKs, and app icons from `raw.githubusercontent.com/Victorious93/…`, only while that screen is open), GitHub widgets (`api.github.com`) and URL Tools (`virustotal.com`, `is.gd`, and a user-supplied URL on Expand). No crash reporter, no analytics SDK.
- The GitHub fine-grained token is stored in EncryptedSharedPreferences / Android Keystore, excluded from Android backup, never logged, and never included in `config.export`.
- A VirusTotal API key, if you save one in URL Tools, is stored the same way (its own `url_tools_secure` prefs file, excluded from backup). It is never logged and never included in `config.export`.
- Notification badge previews stay in memory only. They are never logged and never included in `config.export`.
- Status `detail` text is capped and scanned for secret-like names.
- Backup JSON is launcher preferences only. Signing keys, keystore passwords, API tokens, VictorSMS secrets, and Twilio fields are refused.
- Pairing stores a **certificate fingerprint**, not a private key.
- Android cloud backup of pairing prefs is excluded.
- The wrapping key for the fleet bundle never enters this app.
- The Shizuku enable flag is **not** part of launcher backup JSON.
- Mods master/per-tool flags are **not** part of launcher backup JSON. Import ignores any Mods keys.
- Network Monitor flags and cell-ID history are **not** part of launcher backup JSON and never leave the device. Import ignores Network Monitor keys.

---

## License

GNU General Public License v3.0. See `LICENSE`, `NOTICE`, and `THIRD_PARTY.md`.

## Shortcuts for each Space

Tap **Personal** or **Developer** beside the page label. Tap **Edit shortcuts**, choose buttons and tap **Apply shortcuts**. The row appears above the dock. Swipe the row sideways on narrow screens. Clear every switch to hide it.

- **Search** opens the existing drawer search. The Home search bar has its own setting.
- **Shelf** holds one note per Space, up to 1,000 characters. Save to keep edits, or empty the field and tap **Clear note** to delete it. Hiding the button keeps the note. Notes stay on this device outside launcher exports. Anyone with access to the unlocked Space can read them.
- **Developer tools** opens the existing panel. Opening it grants no access.

All three start off. Unlock the layout to change the buttons. Safe Mode hides the row without erasing choices.
