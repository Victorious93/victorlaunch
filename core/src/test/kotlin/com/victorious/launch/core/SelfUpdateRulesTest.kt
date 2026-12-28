package com.victorious.launch.core

import com.victorious.launch.core.update.InstalledBuild
import com.victorious.launch.core.update.SelfUpdateRules
import com.victorious.launch.core.update.SelfUpdateStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SelfUpdateRulesTest {
    private val cert = "B9:9A:AF:E2:C1:41:8B:5D:64:AA:0D:4B:AC:61:FC:F7:A7:BA:81:44:35:E0:EF:89:E8:AA:55:BE:56:4E:4A:69"
    private val sha = "6e9696e99f159e7dea62aa667715299a75a5a5961759400896d4be36fc4166ef"
    private val otherSha = "a".repeat(64)

    private fun feed(
        versionCode: Int = 1,
        versionName: String = "0.1.0",
        hash: String = sha,
        certSha: String = cert,
        published: String = "2026-12-27T14:49:27Z",
        url: String = "https://github.com/Victorious93/victorlaunch/releases/download/debug-latest/app-debug.apk",
    ) = """
        {"schemaVersion":1,"generatedAt":"2026-12-27T19:08:45Z","apps":[
          {"id":"victorsms","name":"VictorSMS","repo":"Victorious93/victorsms","applicationId":"com.victorious.sms",
           "versionName":"1.0","versionCode":3,"assets":[]},
          {"id":"victorlaunch","name":"VictorLaunch","repo":"Victorious93/victorlaunch","applicationId":"com.victorious.launch",
           "versionName":"$versionName","versionCode":$versionCode,"debugBuild":true,"releaseTag":"debug-latest",
           "publishedAt":"$published","certSha256":"$certSha",
           "assets":[{"abi":"universal","url":"$url","sizeBytes":22266362,"sha256":"$hash"}]}
        ]}
    """.trimIndent()

    private fun installed(
        code: Long = 1,
        name: String = "0.1.0",
        hash: String? = sha,
        updated: Long = SelfUpdateRules.parseTime("2026-12-27T15:00:00Z")!!,
        certs: List<String> = listOf(cert),
    ) = InstalledBuild(code, name, hash, updated, certs)

    @Test
    fun parsesVictorLaunchEntryFromFleetFeed() {
        val r = SelfUpdateRules.parseRelease(feed())!!
        assertEquals(1L, r.versionCode)
        assertEquals("0.1.0", r.versionName)
        assertEquals(sha, r.asset.sha256)
        assertEquals(22266362L, r.asset.sizeBytes)
        assertEquals("debug-latest", r.releaseTag)
        assertEquals(SelfUpdateRules.parseTime("2026-12-27T14:49:27Z"), r.publishedAtMs)
    }

    @Test
    fun ignoresEntriesForOtherAppsAndForeignDownloadHosts() {
        val noLaunch = """{"schemaVersion":1,"generatedAt":"x","apps":[{"id":"a","applicationId":"com.victorious.sms","versionCode":1,"assets":[]}]}"""
        assertNull(SelfUpdateRules.parseRelease(noLaunch))
        assertNull(SelfUpdateRules.parseRelease(feed(url = "https://evil.example/victorlaunch/releases/download/x/app.apk")))
        assertNull(SelfUpdateRules.parseRelease(feed(url = "https://github.com/SomeoneElse/victorlaunch/releases/download/x/app.apk")))
        assertNull(SelfUpdateRules.parseRelease(feed(hash = "not-a-hash")))
    }

    @Test
    fun sameApkIsUpToDate() {
        val r = SelfUpdateRules.parseRelease(feed())!!
        assertEquals(SelfUpdateStatus.UP_TO_DATE, SelfUpdateRules.decide(installed(), r))
    }

    @Test
    fun differentApkPublishedAfterInstallIsAnUpdate() {
        val r = SelfUpdateRules.parseRelease(feed(hash = otherSha, published = "2026-12-28T10:00:00Z"))!!
        assertEquals(SelfUpdateStatus.UPDATE_AVAILABLE, SelfUpdateRules.decide(installed(), r))
    }

    @Test
    fun differentApkPublishedBeforeInstallIsOnlyADifferentBuild() {
        val r = SelfUpdateRules.parseRelease(feed(hash = otherSha, published = "2026-12-20T10:00:00Z"))!!
        assertEquals(SelfUpdateStatus.DIFFERENT_BUILD, SelfUpdateRules.decide(installed(), r))
    }

    @Test
    fun higherVersionCodeIsAnUpdateAndLowerIsNeverOffered() {
        val newer = SelfUpdateRules.parseRelease(feed(versionCode = 2))!!
        assertEquals(SelfUpdateStatus.UPDATE_AVAILABLE, SelfUpdateRules.decide(installed(), newer))
        val older = SelfUpdateRules.parseRelease(feed(versionCode = 1, hash = otherSha, published = "2027-01-01T00:00:00Z"))!!
        assertEquals(SelfUpdateStatus.INSTALLED_NEWER, SelfUpdateRules.decide(installed(code = 2), older))
    }

    @Test
    fun versionNamesCompareNumerically() {
        assertTrue(SelfUpdateRules.compareVersionNames("0.10.0", "0.9.9") > 0)
        assertTrue(SelfUpdateRules.compareVersionNames("1.0", "1.0.1") < 0)
        assertEquals(0, SelfUpdateRules.compareVersionNames("1.2", "1.2.0"))
        assertEquals(0, SelfUpdateRules.compareVersionNames("v0.1.0", "0.1.0"))
        val newer = SelfUpdateRules.parseRelease(feed(versionName = "0.2.0"))!!
        assertEquals(SelfUpdateStatus.UPDATE_AVAILABLE, SelfUpdateRules.decide(installed(), newer))
        val older = SelfUpdateRules.parseRelease(feed(versionName = "0.0.9", hash = otherSha))!!
        assertEquals(SelfUpdateStatus.INSTALLED_NEWER, SelfUpdateRules.decide(installed(), older))
    }

    @Test
    fun feedSignedByAnotherKeyIsRefused() {
        val r = SelfUpdateRules.parseRelease(feed(hash = otherSha, certSha = "00:11:22", published = "2027-01-01T00:00:00Z"))!!
        assertEquals(SelfUpdateStatus.SIGNER_MISMATCH, SelfUpdateRules.decide(installed(), r))
    }

    @Test
    fun downloadMustMatchHashPackageAndInstalledSigner() {
        val r = SelfUpdateRules.parseRelease(feed())!!
        val pkg = "com.victorious.launch"
        assertTrue(SelfUpdateRules.downloadAccepted(r, sha.uppercase(), pkg, listOf(cert), listOf(cert.lowercase())))
        assertFalse(SelfUpdateRules.downloadAccepted(r, otherSha, pkg, listOf(cert), listOf(cert)))
        assertFalse(SelfUpdateRules.downloadAccepted(r, sha, "com.other.app", listOf(cert), listOf(cert)))
        assertFalse(SelfUpdateRules.downloadAccepted(r, sha, pkg, listOf("AA:BB"), listOf(cert)))
        assertFalse(SelfUpdateRules.downloadAccepted(r, sha, pkg, emptyList(), listOf(cert)))
        assertFalse(SelfUpdateRules.downloadAccepted(r, sha, pkg, listOf(cert), emptyList()))
    }

    @Test
    fun quietCheckRunsAtMostOnceADay() {
        val now = 10 * SelfUpdateRules.DAY_MS
        assertTrue(SelfUpdateRules.quietCheckDue(true, 0, now))
        assertFalse(SelfUpdateRules.quietCheckDue(true, now - SelfUpdateRules.DAY_MS / 2, now))
        assertTrue(SelfUpdateRules.quietCheckDue(true, now - SelfUpdateRules.DAY_MS, now))
        assertFalse(SelfUpdateRules.quietCheckDue(false, 0, now))
    }

    @Test
    fun bannerOnlyForUndismissedUpdates() {
        assertTrue(SelfUpdateRules.bannerVisible(SelfUpdateStatus.UPDATE_AVAILABLE, sha, null))
        assertFalse(SelfUpdateRules.bannerVisible(SelfUpdateStatus.UPDATE_AVAILABLE, sha, sha))
        assertTrue(SelfUpdateRules.bannerVisible(SelfUpdateStatus.UPDATE_AVAILABLE, sha, otherSha))
        assertFalse(SelfUpdateRules.bannerVisible(SelfUpdateStatus.DIFFERENT_BUILD, sha, null))
        assertFalse(SelfUpdateRules.bannerVisible(SelfUpdateStatus.UP_TO_DATE, sha, null))
    }

    @Test
    fun feedUrlMustBeHttpsOnAnAllowedHost() {
        assertTrue(SelfUpdateRules.isAllowedFeedUrl(SelfUpdateRules.DEFAULT_FEED_URL))
        assertFalse(SelfUpdateRules.isAllowedFeedUrl("http://victorious93.github.io/fleet-manifest/fleet-manifest.json"))
        assertFalse(SelfUpdateRules.isAllowedFeedUrl("https://example.com/fleet-manifest.json"))
        assertFalse(SelfUpdateRules.isAllowedFeedUrl("https://victorious93.github.io.example.com/x.json"))
    }
}
