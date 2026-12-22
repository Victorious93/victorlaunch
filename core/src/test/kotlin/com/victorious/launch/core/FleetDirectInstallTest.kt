package com.victorious.launch.core

import com.victorious.launch.core.fleet.FleetApp
import com.victorious.launch.core.fleet.FleetAsset
import com.victorious.launch.core.fleet.FleetDirectInstall
import com.victorious.launch.core.fleet.FleetInstallPins
import com.victorious.launch.core.fleet.FleetManifest
import com.victorious.launch.core.fleet.FleetPins
import com.victorious.launch.core.fleet.FleetPlanner
import com.victorious.launch.core.fleet.FleetRowState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FleetDirectInstallTest {
    private val smsCert = FleetInstallPins.INSTALL.getValue("com.victorious.sms").first()
    private val sha = "c".repeat(64)

    private fun asset(abi: String, url: String = "https://github.com/Victorious93/victorsms/releases/download/v0.4.0/app-$abi.apk", s: String = sha) =
        FleetAsset(abi, url, 1000, s)

    private val sms =
        FleetApp(
            id = "victorsms", name = "VictorSMS", repo = "Victorious93/victorsms", applicationId = "com.victorious.sms",
            versionName = "0.4.0", versionCode = 40, debugBuild = true, releaseTag = "v0.4.0", certSha256 = smsCert,
            assets = listOf(asset("armeabi-v7a"), asset("arm64-v8a"), asset("x86_64")),
        )

    @Test
    fun everyFleetAppIsPinnedForInstallButNotForTheTheme() {
        assertEquals(16, FleetInstallPins.INSTALL.size)
        assertTrue(FleetInstallPins.isTrusted("com.victorious.sms", smsCert))
        // Install pins must not widen who may read the fleet theme.
        assertFalse(FleetPins.isTrusted("com.victorious.sms", smsCert))
        assertFalse(FleetInstallPins.isTrusted("com.victorious.sms", FleetPins.CONTROLLER_DEBUG))
        assertFalse(FleetInstallPins.isTrusted("com.victorious.sms", null))
        // Older pins still count.
        assertTrue(FleetInstallPins.isTrusted("ai.droidcommand.app", FleetPins.CONTROLLER_DEBUG))
    }

    @Test
    fun pinsAreWellFormed() {
        FleetInstallPins.INSTALL.forEach { (pkg, pins) ->
            pins.forEach { pin ->
                assertEquals(pkg, 64, FleetPins.normalize(pin).length)
                assertTrue(pkg, FleetDirectInstall.isSha256(FleetPins.normalize(pin)))
            }
        }
    }

    @Test
    fun onlyOwnRepoReleaseDownloadsOverHttps() {
        val ok = "https://github.com/Victorious93/victorsms/releases/download/v0.4.0/app.apk"
        assertTrue(FleetDirectInstall.isAllowedAssetUrl(ok, "Victorious93/victorsms"))
        assertTrue(FleetDirectInstall.isAllowedAssetUrl(ok, "victorsms"))
        assertFalse(FleetDirectInstall.isAllowedAssetUrl(ok.replace("https", "http"), "Victorious93/victorsms"))
        assertFalse(FleetDirectInstall.isAllowedAssetUrl(ok, "Victorious93/victorlaunch"))
        assertFalse(FleetDirectInstall.isAllowedAssetUrl(ok.replace("Victorious93", "someone"), "someone/victorsms"))
        assertFalse(FleetDirectInstall.isAllowedAssetUrl("https://evil.example/Victorious93/victorsms/releases/download/v/app.apk", "Victorious93/victorsms"))
        assertFalse(FleetDirectInstall.isAllowedAssetUrl("https://github.com.evil.example/Victorious93/victorsms/releases/download/v/app.apk", "Victorious93/victorsms"))
        assertFalse(FleetDirectInstall.isAllowedAssetUrl("$ok?x=1", "Victorious93/victorsms"))
        assertFalse(FleetDirectInstall.isAllowedAssetUrl(ok.replace(".apk", ".zip"), "Victorious93/victorsms"))
        assertTrue(FleetDirectInstall.isAllowedDownloadHost("objects.githubusercontent.com"))
        assertFalse(FleetDirectInstall.isAllowedDownloadHost("githubusercontent.com.evil.example"))
    }

    @Test
    fun picksThePhonesAbiThenUniversal() {
        assertEquals("arm64-v8a", FleetDirectInstall.pickAsset(sms, listOf("arm64-v8a", "armeabi-v7a"))?.abi)
        assertEquals("armeabi-v7a", FleetDirectInstall.pickAsset(sms, listOf("armeabi-v7a"))?.abi)
        assertNull(FleetDirectInstall.pickAsset(sms, listOf("x86")))
        val withUniversal = sms.copy(assets = sms.assets + asset("universal"))
        assertEquals("universal", FleetDirectInstall.pickAsset(withUniversal, listOf("x86"))?.abi)
        val badSha = sms.copy(assets = listOf(asset("arm64-v8a", s = "nope"), asset("universal")))
        assertEquals("universal", FleetDirectInstall.pickAsset(badSha, listOf("arm64-v8a"))?.abi)
    }

    @Test
    fun blockersAndDownloadChecks() {
        val manifest = FleetManifest(1, "2026-12-19T12:03:27Z", listOf(sms, sms.copy(applicationId = "com.example.x", certSha256 = smsCert)))
        val rows = FleetPlanner.plan(manifest, installed = mapOf("com.victorious.sms" to (40 to "0.4.0")))
        assertEquals(FleetRowState.UP_TO_DATE, rows[0].state)
        assertEquals("Already current", FleetDirectInstall.blocker(rows[0], listOf("arm64-v8a")))
        assertEquals(FleetRowState.UNTRUSTED, rows[1].state)
        assertNotNull(FleetDirectInstall.blocker(rows[1], listOf("arm64-v8a")))

        val fresh = FleetPlanner.plan(manifest.copy(apps = listOf(sms)), installed = emptyMap()).single()
        assertNull(FleetDirectInstall.blocker(fresh, listOf("arm64-v8a")))
        val a = FleetDirectInstall.pickAsset(fresh.app, listOf("arm64-v8a"))!!
        assertTrue(FleetDirectInstall.downloadMatches(fresh, a, listOf(smsCert), sha.uppercase()))
        assertFalse(FleetDirectInstall.downloadMatches(fresh, a, listOf(smsCert), "d".repeat(64)))
        assertFalse(FleetDirectInstall.downloadMatches(fresh, a, listOf(FleetPins.CONTROLLER_DEBUG), sha))
    }

    @Test
    fun onlyTheAppTheRowNamesMayBeInstalled() {
        val row = FleetPlanner.plan(FleetManifest(1, "2026-12-19T12:03:27Z", listOf(sms)), installed = emptyMap()).single()
        assertTrue(FleetPlanner.packageMatchesRow(row, "com.victorious.sms"))
        // Same signer, different app: fleet apps can share a key, so the signer alone is not enough.
        assertFalse(FleetPlanner.packageMatchesRow(row, "com.victorious.launch"))
        assertFalse(FleetPlanner.packageMatchesRow(row, "com.victorious.sms.evil"))
        assertFalse(FleetPlanner.packageMatchesRow(row, ""))
        assertFalse(FleetPlanner.packageMatchesRow(row, null))
    }

    @Test
    fun anExtraPinOnlyVouchesForItsOwnPackage() {
        val stranger = sms.copy(id = "x", applicationId = "com.example.stranger")
        val manifest = FleetManifest(1, "t", listOf(stranger))
        // The SMS cert pinned for SMS must not make a row for another package trusted.
        val pins = mapOf("com.victorious.sms" to listOf(smsCert))
        assertFalse(FleetPlanner.plan(manifest, emptyMap(), pins).single().trusted)
        // Pinned for that package, it does count.
        val own = mapOf("com.example.stranger" to listOf(smsCert))
        assertTrue(FleetPlanner.plan(manifest, emptyMap(), own).single().trusted)
    }
}
