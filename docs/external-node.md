# EXTERNAL_NODE bridge (VictorLaunch)

Status: **documented contract**. The inbound Messenger service and the
JVM dispatcher exist in this tree so `node.status.get` /
`capabilities.get` / `config.export|import` can be real. The debug
controller is **pinned** in `TrustedPeers` so a matching
`ai.droidcommand.app` install can bind without a Settings tap. Live
traffic against a running controller is **unverified**.

Aligned with droidcommand-AI `docs/specs/REMOTE_CONTROL.md` as frozen
in PRs **#233** and **#234** (envelope v1.1).

---

## Transport

- Binding: Android `Messenger` (newline-delimited JSON in the message
  bundle).
- Action: `com.victorious.launch.action.BRIDGE`
- `Message.what`: `1` request, `2` response
- Bundle keys: `request` / `response` (UTF-8 JSON)
- `protocol_major` 1. Minor **1** is advertised in `capabilities.get`.
  Do not require `protocol_minor` on the request.

Authorization is **package + signing certificate** of
`Message.sendingUid`. Never a phone number, keyword, or payload field.

VictorLaunch’s **own** debug APK cert (what other fleet nodes pin for
`com.victorious.launch`) is published as a SHA-256 only — see
`keystore/README.md`. The keystore and passwords are not in this tree.
The previously committed debug cert
`1B:06:A8:9E:7F:F5:BA:21:C9:A4:F8:F1:F0:4F:95:E5:62:78:A1:22:18:AD:37:33:28:CE:E7:83:1D:4F:BA:CA`
is **REVOKED**. Git history still contains that JKS; do not trust it.

### Pinned controller (trusted-peer allowlist)

The outbound status pull binds `ai.droidcommand.app` /
`ai.droidcommand.app.action.BRIDGE` only when that APK’s signing cert
matches a pinned row (or an extra Settings pairing row). Inbound
bridge calls use the same allowlist.

| Package | Kind | SHA-256 |
|---|---|---|
| `ai.droidcommand.app` | debug | `88:00:51:A6:D9:5D:38:DD:8D:81:E1:93:1E:17:05:48:03:87:D5:93:C3:09:43:53:99:68:E6:EF:11:A0:C8:4D` |
| `ai.droidcommand.app` | release | **TBD** — slot reserved; a blank/TBD value does **not** authorize |

Comparison is colon-insensitive and case-insensitive.

### Pinned controller: ask first (changed 2026-12-24)

Victorious chose **ask first**. The pinned debug controller
(`ai.droidcommand.app` + the debug cert above) may *ask* for
`app.launch`, `layout.set` and `panel.open` even with the generic
"other peers" switch off, but each request waits for an on-device
**Allow** (`ConfirmActivity`). The prompt also offers **Always allow**,
which is the same as Settings → DroidCommand AI full control →
**Always allow without asking**. That switch is **off by default**.

Why: DroidCommand AI's debug keystore and its password are committed to
its public repo [Certain], so anyone can sign an APK that matches this
pin. Until a private release key is pinned, the pin alone is not enough
to act without asking.

- With Always allow off, `capabilities.get` for the controller reports
  `requiresConfirm: true` for those three ops.
- The preference moved to a new key (`controller_always_allow`), so
  installs that had the old ON-by-default switch start at ask first.
- Every **other** peer keeps the old defaults: external control **OFF**,
  `layout.set` always `requiresConfirm: true`, and never Always allow.
- Package+cert authorization, replay/nonce/ttl and the audit log still
  apply. `config.import` / backup **cannot** turn Always allow on.
  `config.export` / `config.import` stay `remoteAllowed: false`.

---

## Envelope v1.1 (flat fields)

CamelCase inside the envelope. If the caller wraps a BridgeRequest, the
same names live under `parameters` and `requestId` **is** the outer
`request_id`.

| Field | Type | Notes |
|---|---|---|
| `op` | string | Operation name |
| `requestId` | string | Correlate the response |
| `targetNodeRef` | string | This node’s id, `com.victorious.launch`, or (when we are the client) `controller` |
| `actionRef` | string | Optional; ignored for standalone ops |
| `params` | object | Default `{}`. Unknown keys ignored. `args` is accepted as an alias. |
| `nonce` | string | 128-bit unique (32 hex chars, or UUID) |
| `timestampMs` | number | Epoch ms |
| `ttlMs` | number | Default `120000`, max `300000` |
| `destructive` | bool | Advisory only |
| `trigger` | object | Optional, informational |

Example (NDJSON-style object):

```json
{
  "op": "capabilities.get",
  "requestId": "6f1a9c2e-3b84-4d91-9e0a-11a0c84d0001",
  "targetNodeRef": "victorlaunch-aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",
  "actionRef": "",
  "params": {},
  "nonce": "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",
  "timestampMs": 1760920000000,
  "ttlMs": 120000,
  "destructive": false
}
```

When VictorLaunch **pulls the controller** it sends the controller’s
outer BridgeRequest (`operation`, snake_case wrapper) with the frozen
top-level fields inside `parameters` (`args`, not `params`).

### DroidCommand AI's plain frame (`ControllerWire`, 24 Dec 2026)

DroidCommand's `MessengerBridgeClient` sends `{protocol_major, request_id, target_node_id: "victorlaunch", operation,
timeout_ms, parameters}` with the operation's own parameters directly in `parameters` and no nonce or time. Before this,
VictorLaunch refused that frame (no nonce, unknown target) and DroidCommand refused VictorLaunch's replies (no `node_id`).
Now, when `parameters` holds none of the envelope's own fields (`nonce`, `params`, `args`, `actionRef`, `targetNodeRef`,
`op`, `timestampMs`):

- `parameters` are the op's params, `target_node_id: "victorlaunch"` (DroidCommand's catalog id) names this launcher,
  the nonce is the first 128 bits of SHA-256 of `request_id` (so the same frame twice is a `replay_detected`), the
  time is VictorLaunch's own clock and the ttl is `timeout_ms`.
- A plain frame can't say `destructive`, so it can't run `island.wipe`; DroidCommand sends that one wrapped.
- Every reply now carries `node_id`: `victorlaunch` when the request named that, otherwise this launcher's node id.

Who may call what is unchanged: pairing, the pinned-controller check and each op's own gate apply to both frames.

---

## Replay protection

Keyed by `(sourceNodeRef, nonce)` where `sourceNodeRef` is the caller
package list from `sendingUid`, not a payload field. Cache retention ≥
10 minutes.

Reject:

| Condition | Error |
|---|---|
| `now > timestampMs + ttlMs` | `expired` |
| `timestampMs > now + 120000` | `expired` (future skew only) |
| seen `(sourceNodeRef, nonce)` | `replay_detected` |

Past validity is TTL-only (PR #234). A request with
`timestampMs = now - 200000` and `ttlMs = 300000` is still valid.

---

## `capabilities.get`

Returns `protocolMajor: 1`, `protocolMinor: 1`, and per-op
`{ name, kind, remoteAllowed, requiresConfirm }`.

| Op | kind | remoteAllowed (default) | requiresConfirm |
|---|---|---|---|
| `capabilities.get` | read | true | false |
| `node.status.get` | read | true | false |
| `network.status` | read | true | false |
| `fleet.list` | read | true | false |
| `fleet.actions.list` | read | true | false |
| `layout.get` | read | true | false |
| `installed.list` | read | true | false |
| `running.list` | read | true | false |
| `config.export` | action | **false** | false |
| `config.import` | action | **false** | **true** |
| `app.launch` | action | false (true for pinned controller) | false |
| `layout.set` | action | false (true for pinned controller) | **true** (false for pinned controller) |
| `panel.open` | action | false (true for pinned controller) | false |
| `fleet.action.open` | action | pinned controller with full control on, or other peers with the switch on | **true for every caller** |
| `island.wipe_timer.get` | read | **pinned controller only** | false |
| `island.wipe_timer.set` | action | **pinned controller only** | **true for every caller** |
| `island.remote_wipe.set` | action | **pinned controller only** | **true for every caller** |
| `island.apps.list` | read | **pinned controller only** | false |
| `island.app.set` | action | **pinned controller only** | **true for every caller** |
| `island.app.permission` | action | **pinned controller only** | **true for every caller** |
| `island.wipe` | destructive | **pinned controller only**, and only while the remote wipe is on | false (a lost phone can't answer) |
| `phone.wipe.set` | action | **pinned controller only**; turning it on needs root | **true for every caller** |
| `phone.wipe` | destructive | **pinned controller only**, and only while the whole-phone wipe is on | false (a lost phone can't answer) |

---

## Read ops

- `capabilities.get` — table above.
- `fleet.list` — pairing rows this launcher knows (may be empty).
- `fleet.actions.list` — the public actions installed fleet apps offer in their long-press menus
  (`packageName`, `id`, `label`, `kind`: open, info, sendto, view, shortcut, explicit). Locked apps
  are left out. No intent data, shortcut ids or activity names are sent, and nothing runs.
- `layout.get` — dock / workspace / grid. Real prefs, not samples.

## island.wipe_timer.get / island.wipe_timer.set

The Island inactivity wipe (`docs/INACTIVITY_WIPE.md`): DroidCommand AI is its control panel, and VictorLaunch counts
down and erases the Island work profile. Both ops answer only the pinned controller (DroidCommand's package and
signing certificate, checked by `BridgeService`) and VictorLaunch's own UI. Any other caller gets `unauthorized`, even
with the external-control switch on.

- `island.wipe_timer.get`, no params. Returns `available`, `enabled`, `timeout_hours`, `remaining_minutes` (when on),
  `work_profile`, `screen_lock`, `default_home`, `warnings_can_show` (notifications allowed), `wipe_pending` (an
  inactivity or remote wipe was asked and Island isn't gone yet) and `remote_wipe_enabled`.
- `island.wipe_timer.set`, params `enabled` (JSON true or false) and optional `timeout_hours` (whole number, 2 to 720,
  default 72). Anything else is `invalid_parameters` before any prompt. Every change, turning it off included, waits
  for **Allow** on the phone. Turning it on needs an Island work profile and a screen lock, or it fails with
  `not_available`. Turning it on, or changing the length, starts a full countdown. `dryRun` checks without applying.

## island.remote_wipe.set / island.wipe

Same callers as above: the pinned controller and VictorLaunch's own UI only.

- `island.remote_wipe.set`, param `enabled` (JSON true or false) and nothing else. Every change waits for **Allow** on
  the phone. Turning it on needs an Island work profile and a screen lock (`not_available` otherwise). Returns the
  `island.wipe_timer.get` state.
- `island.wipe`, param `wipe_id` (8 to 64 letters, digits or `-`) and nothing else, with `destructive: true` on the
  envelope; anything else is `invalid_parameters`. Refused with `capability_off` while the remote wipe is off. No
  prompt: it is for a phone its owner no longer has. Returns `wipe_id` and `state`: `wiping`, `already_wiping` (a wipe
  is under way; nothing new starts) or `no_island`. `dryRun` checks without wiping. VictorLaunch does not check where
  the wipe came from beyond the pinned controller; DroidCommand checks the coordinator's signature first.

## phone.wipe.set / phone.wipe

The rooted whole-phone wipe (`docs/INACTIVITY_WIPE.md`). `phone.wipe.set` takes `enabled` and optional `timer` (JSON
booleans; `timer` needs `enabled`), waits for Allow, and answers the `island.wipe_timer.get` state, which now also
carries `phone_wipe_enabled` and `phone_wipe_on_timer`. Turning it on fails with `not_available` unless Dev panel →
Allow root is on and `su` gives uid 0. `phone.wipe` takes `wipe_id` only and `destructive: true`, and answers `state`:
`resetting` (the factory reset was asked through root), `island_instead` (root failed, so Island is being erased) or
`no_island`. While the whole-phone wipe is off it fails with `capability_off`.

## island.apps.list / island.app.set / island.app.permission

App control for apps **inside Island only**, through VictorLaunch's profile-owner powers, so no Shizuku or root is
needed and it keeps working after a reboot. Your personal apps can't be reached this way. Same callers as the wipe ops:
the pinned controller and VictorLaunch's own UI.

- `island.apps.list`, no params: `available`, `work_profile`, `paused`, and `apps` (`package`, `label`, `suspended`)
  for Island's launchable apps. Hidden apps aren't launchable, so they don't appear; a paused Island lists none.
- `island.app.set`, params `package` and `action` (`freeze`, `unfreeze`, `hide`, `unhide`), strings only, nothing
  else. Clone, offline mode and the wipe stay on VictorLaunch's own Island screen. VictorLaunch's own Island copy is
  refused.
- `island.app.permission`, params `package`, `permission` (the full `android.permission.` name of a runtime permission
  on the same list as droidcommand-AI's `RuntimePermissions.ALLOWED`) and `state` (`granted`, `denied`, `default`).
  `granted` and `denied` lock the permission so the app can't change it; `default` gives it back to the app's prompt.
- Both changes wait for **Allow** on the phone every time, and fail with `not_available` when Island is missing or
  paused. The reply is `state: "sent"`: the change is handed to Island's own copy of VictorLaunch, which doesn't
  answer back, so read `island.apps.list` to check a freeze. `dryRun` checks without sending.
- [Likely, not checked on a phone] Since Android 12, a work profile's owner can deny but not grant sensor permissions
  (location, camera, microphone, body sensors); Android then ignores the grant.

## fleet.action.open

Params: `packageName` and `id`, both from `fleet.actions.list`. VictorLaunch looks the action up
again before anything else, so an app locked or removed since the list was read is refused
(`permission` / `not_found`). Mesh and router VPN switches are listed but never opened over the
bridge (`permission`). Missing params: `invalid_parameters`.

Every caller, the pinned controller included, then waits for **Allow** on the phone; the prompt
names the action and the app. Deny: `confirmation_required`. No answer within the envelope ttl:
`expired`. With `dryRun: true` the checks run and nothing opens or prompts. The pinned controller
needs **Allow controller full control** on; other peers need **Allow other peers** on
(`external_control_disabled` otherwise). The action opens through the same public intent or
published shortcut as its long-press menu item.
- `installed.list` — `LauncherApps` across profiles.
- `running.list` — usage stats. Without `PACKAGE_USAGE_STATS` granted:
  error category `permission`. If the API is missing: `not_available`.
- `node.status.get` — this process (`node_health`, plus `network` when
  the Network Monitor is enabled). Never a scrape of Mesh/VPN/SMS.
- `network.status` — on-device radio JSON (RAT, RSRP/RSRQ/SINR, cell
  ID, alerts). `enabled: false` when the monitor is off. Limits string
  is always present. Not a lock confirmation.

---

## Action ops

For the **pinned debug controller** (kill switch ON, Victorious's choice):
`app.launch`, `layout.set`, `panel.open` run immediately. No confirm
sheet. This is a known deviation from “destructive ops always gated”.

For **every other peer**: those ops run **only when** the generic
external-control switch is ON. It is **OFF by default**. Otherwise
`external_control_disabled`. `layout.set` also needs on-device
confirmation: the bridge holds the reply, shows an Allow/Deny prompt on
the device, and answers with the real result once the user decides.
Deny returns `confirmation_required`; no answer before the envelope ttl
returns `expired`.

Read ops (`capabilities.get`, `fleet.list`, `layout.get`,
`installed.list`, `running.list`, …) answer directly for any **paired**
(package+cert-verified) caller, whatever the switch state, per the
Fleet Orchestrator contract. Only the action ops above need the switch.
Unpaired callers get `not_paired` for everything. `capabilities.get`
reports the switch state as `externalControlEnabled`.

### Params

| op | params | errors |
| --- | --- | --- |
| `app.launch` | `packageName` (required) | `invalid_parameters`, `not_found`, `permission` (the app is locked in Lockdown and needs biometrics on the phone) |
| `panel.open` | `panel`: `home`, `drawer`, `island`, `settings`, `help`, `mods`, `network`, `fleet`, `gestures` (default `drawer`) | `not_found` |
| `layout.set` | any of `dock` (≤10 package names), `workspace` (`[{packageName,x,y,page?}]`), `gridColumns` (3..6); unknown keys rejected | `invalid_parameters` |
| `running.list` | — | `permission` without usage access, `not_available` |

Every remote action (including denials) is appended to an in-process
audit log and `Log.i("VictorLaunchAudit", …)`.

`config.export` / `config.import` cover **launcher preferences only**.
A remote caller — **including the controller** — gets `capability_off`
(`remoteAllowed: false`). `config.import` supports `params.dryRun` /
envelope `dryRun`. After any successful import, `externalControlEnabled`
is forced **false** and any `controllerFullControl` flag in the file is
ignored. VictorLaunch may ask the controller to export/import the fleet
bundle but does not wrap or unwrap that file.

---

## Errors

`invalid_parameters`, `not_paired`, `not_found`, `internal`,
`unauthorized`, `replay_detected`, `expired`,
`external_control_disabled`, `confirmation_required`,
`unsupported_op`, `capability_off`, plus `permission` /
`not_available` for `running.list`.

`targetNodeRef` blank → `invalid_parameters`. Unknown id →
`not_found`. Literal `controller` is used when **we** call the
controller, not as a name for this node.

---

## What is not in this document

Live privileged execution, Kali/pentest gates (this app has none),
holding a backup wrapping key, scraping peer nodes, or a claim that
the bridge was tested on a device.
