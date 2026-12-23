# Roadmap — VictorLaunch

Victorious Framework · 2026-12-12. One PR per item. Merging publishes `debug-latest`; since 2026-12-16 the owner's standing rule is to merge each PR once CI is green.

| # | Item | Why | Done when |
|---|---|---|---|
| L1 | Robolectric tests for the exported surfaces (done 2026-12-22: `app/src/test/.../ExportedSurfacesTest.kt`) | `:app` has 0 tests, and `BridgeService` and `FleetThemeProvider` are the parts other apps can reach. | Tests show an unknown package or wrong certificate is refused by both, and CI runs `:app:testDebugUnitTest`. |
| L2 | Bridge check against a live controller | Bridge traffic is documented as unverified. | `node.status.get` round trip with droidcommand-AI recorded on a device, and `docs/external-node.md` updated. |
| L3 | Hide / Lock toggles (done 2026-12-22, not phone-tested) | Placeholder in the manual (Island section). | Toggles work and the placeholder line is gone. |
| L4 | Move logic from `:app` to `:core` (done 2026-12-22: shell builders were already in `:core`; Island command parsing and checks now are too, in `IslandCommands`) | Keeps logic testable. | Island and network command building live in `:core` with tests. |
| L5 | Release-signed build | Only debug builds exist. | Signed release from CI secrets, only when the owner asks. |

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
