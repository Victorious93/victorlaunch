# Roadmap — VictorLaunch

Victorious Framework · 2026-12-12. One PR per item. Draft PRs only; merging publishes `debug-latest`, so merge only on the owner's word.

| # | Item | Why | Done when |
|---|---|---|---|
| L1 | Robolectric tests for the exported surfaces (done 2026-12-22: `app/src/test/.../ExportedSurfacesTest.kt`) | `:app` has 0 tests, and `BridgeService` and `FleetThemeProvider` are the parts other apps can reach. | Tests show an unknown package or wrong certificate is refused by both, and CI runs `:app:testDebugUnitTest`. |
| L2 | Bridge check against a live controller | Bridge traffic is documented as unverified. | `node.status.get` round trip with droidcommand-AI recorded on a device, and `docs/external-node.md` updated. |
| L3 | Hide / Lock toggles | Placeholder in the manual (Island section). | Toggles work and the placeholder line is gone. |
| L4 | Move logic from `:app` to `:core` (done 2026-12-22: Island commands in `core/island/IslandCommand.kt` with `IslandCommandTest`; network and Shizuku command builders were already in `:core` with `NetworkMonitorTest` and `ShizukuGateTest`) | Keeps logic testable. | Island and network command building live in `:core` with tests. |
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

Later: Quickstep recents and a Lawnchair preference overlay would need the Lawnchair tree (`docs/LAWNCHAIR_REBASE.md`); treat as a separate decision, not a queue item.
