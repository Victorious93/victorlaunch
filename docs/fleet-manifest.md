# Fleet update manifest (VictorLaunch client)

**Status:** schemaVersion **1** is published by
[Victorious93/fleet-manifest](https://github.com/Victorious93/fleet-manifest)
(`schema.json`, live feed `fleet-manifest.json`). This is **not**
provisional.

## Direct install (since 2026-12-21)

Opening Settings → Install / Update fleet apps reads the live feed from
`https://victorious93.github.io/fleet-manifest/fleet-manifest.json`
(1 MB cap). It does not poll in the background.

Tapping **Install** or **Update** on a trusted row:

1. picks the asset for the phone's first supported ABI, else `universal`;
2. downloads it only from `https://github.com/Victorious93/<the row's repo>/releases/download/…apk`,
   following redirects only to `release-assets.githubusercontent.com` or
   `objects.githubusercontent.com`, over https, capped at the feed's size;
3. refuses the file unless its SHA-256 equals the asset's `sha256` and a
   signer equals the row's `certSha256`, which must be pinned in the app;
4. hands it to `PackageInstaller`, which shows the **system confirm sheet**.

Offline, a local `fleet-manifest.json` and a local APK (Open Document)
still work the same way.

### Icons for apps that aren't installed

The feed has no icon field. For a row whose app isn't installed, the list
tries, in order, these files in the app's own repo **at the release tag the
feed names**, on `https://raw.githubusercontent.com/Victorious93/<repo>/<tag>/`:

1. `fastlane/metadata/android/en-US/images/icon.png`
2. `app/src/main/res/mipmap-xxxhdpi/ic_launcher.png`
3. `app/src/main/res/mipmap-xxxhdpi/ic_launcher.webp`
4. `app/src/main/res/mipmap-xxxhdpi/ic_launcher_round.png`

Only `Victorious93` repos, no redirects, 512 KB cap, and the bytes must be a
PNG or WebP that Android can decode. A hit is cached for 7 days (and again
whenever the release tag changes), a miss for 1 day. Otherwise the row keeps
its letter tile. A repo whose launcher icon is only an adaptive XML vector has
no file here to read, so it shows the letter until it adds
`fastlane/metadata/android/en-US/images/icon.png`.

## Schema (v1)

Required top-level: `schemaVersion` (const 1), `generatedAt`, `apps[]`.

Per app: `id`, `name`, `repo`, `applicationId`, `versionName`,
`versionCode`, `debugBuild`, `releaseTag`, `releaseNotesUrl`,
`publishedAt`, `certSha256` (colon-hex or JSON null), `assets[]`
(`abi`, `url`, `sizeBytes`, `sha256` lowercase hex).

## Trust

An entry is trusted only when `certSha256` is non-null **and** that
digest is pinned in VictorLaunch for that `applicationId`. The feed can
never add a pin.

Install pins (`FleetInstallPins.INSTALL` in `:core`) cover all 16 apps in
the feed. Each was read from the app's release APK signing block on
2026-12-21 and matched the feed's `certSha256` (feed generated
2026-12-19). [Certain] for those files. A key change in any app needs a
new pin in VictorLaunch.

The older `FleetPins.KNOWN` list (controller, VictorLaunch, the three
BOUND_COMPANION apps) still counts for install, and it alone decides who
may read the fleet theme provider: install pins do not widen that.

The downloaded or picked APK's signer must match the row's `certSha256`,
and its SHA-256 must match the asset's `sha256`.

## Live feed

https://victorious93.github.io/fleet-manifest/fleet-manifest.json

VictorLaunch reads it directly. To install offline, copy it onto the
phone and use **Load local manifest**.
