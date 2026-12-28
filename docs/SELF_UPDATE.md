# Update VictorLaunch from inside VictorLaunch

For the Fleet Guide handbook.

- Where: Settings → Setup & backup → **Update VictorLaunch** → **Check for updates**.
- Source: the public fleet feed `https://victorious93.github.io/fleet-manifest/fleet-manifest.json`,
  entry `com.victorious.launch`. Its APK link is the public `debug-latest` release
  (`https://github.com/Victorious93/victorlaunch/releases/download/debug-latest/app-debug.apk`).
  Both answer without sign-in. No token is stored in or sent by the app.
- Comparison: versionCode, then versionName, then the installed base APK's SHA-256 against the
  feed's SHA-256. When the versions match and the hash differs, the release counts as newer only
  if it was published after the installed copy was installed. Otherwise it is shown as a
  different build that can be installed by hand, and the daily check does not announce it.
- Install: download to the app cache with progress, verify SHA-256, package name and that the
  signer matches the installed app, then a PackageInstaller session with Android's confirm
  screen. Uses the existing `REQUEST_INSTALL_PACKAGES`; no new permission and no priv-app
  allowlist change. No silent install.
- Quiet check: at most once a day, on by default, switch in the same section. Shows a neon
  banner on Home (Update / Later).
- After a self-update a `MY_PACKAGE_REPLACED` receiver asks for Home again.
- Not tested on a real phone.
