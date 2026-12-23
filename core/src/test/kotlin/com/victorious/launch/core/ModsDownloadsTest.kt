package com.victorious.launch.core

import com.victorious.launch.mods.AppFacts
import com.victorious.launch.mods.ModsAssetKind
import com.victorious.launch.mods.ModsDownloads
import com.victorious.launch.mods.ModsTool
import com.victorious.launch.mods.ModuleFacts
import com.victorious.launch.mods.ModuleFit
import com.victorious.launch.mods.PatchFit
import com.victorious.launch.mods.XposedCompat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ModsDownloadsTest {
    private val hex = "a".repeat(64)
    private fun release(vararg assets: Pair<String, String>) =
        """{"tag_name":"v1.0","assets":[${assets.joinToString(",") { (name, url) -> """{"name":"$name","browser_download_url":"$url","size":1000,"digest":"sha256:$hex"}""" }}]}"""

    @Test
    fun picksTheZygiskReleaseZipForLsposed() {
        val src = ModsDownloads.sources(ModsTool.LSPOSED).first()
        assertEquals(ModsAssetKind.MODULE_ZIP, src.kind)
        val base = "https://github.com/${src.owner}/${src.repo}/releases/download/v1.0/"
        val rel =
            ModsDownloads.parseRelease(
                release(
                    "LSPosed-v1.0-riru-release.zip" to base + "LSPosed-v1.0-riru-release.zip",
                    "LSPosed-v1.0-zygisk-debug.zip" to base + "LSPosed-v1.0-zygisk-debug.zip",
                    "LSPosed-v1.0-zygisk-release.zip" to base + "LSPosed-v1.0-zygisk-release.zip",
                ),
            )
        val pick = ModsDownloads.pickAsset(rel, src)!!
        assertEquals("LSPosed-v1.0-zygisk-release.zip", pick.name)
        assertEquals(hex, pick.sha256)
    }

    @Test
    fun picksTheManagerApkForLspatchAndRefusesOtherRepos() {
        val src = ModsDownloads.sources(ModsTool.LSPATCH).first()
        val base = "https://github.com/${src.owner}/${src.repo}/releases/download/v1.0/"
        val rel =
            ModsDownloads.parseRelease(
                release(
                    "jar-v1.0-release.jar" to base + "jar-v1.0-release.jar",
                    "manager-v1.0-release.apk" to base + "manager-v1.0-release.apk",
                    "evil-manager.apk" to "https://github.com/someone/else/releases/download/v1/evil-manager.apk",
                ),
            )
        assertEquals("manager-v1.0-release.apk", ModsDownloads.pickAsset(rel, src)!!.name)
        val onlyEvil = ModsDownloads.parseRelease(release("evil.apk" to "https://github.com/someone/else/releases/download/v1/evil.apk"))
        assertNull(ModsDownloads.pickAsset(onlyEvil, src))
    }

    @Test
    fun digestsHostsAndNames() {
        assertEquals(hex, ModsDownloads.parseDigest("sha256:" + hex.uppercase()))
        assertNull(ModsDownloads.parseDigest("md5:abc"))
        assertTrue(ModsDownloads.digestOk(null, "anything"))
        assertFalse(ModsDownloads.digestOk(hex, "b".repeat(64)))
        assertTrue(ModsDownloads.isAllowedHost("release-assets.githubusercontent.com"))
        assertFalse(ModsDownloads.isAllowedHost("example.com"))
        assertEquals("a_b.zip", ModsDownloads.safeFileName("a b.zip"))
        ModsTool.entries.forEach { assertTrue(it.name, ModsDownloads.sources(it).isNotEmpty()) }
    }

    @Test
    fun moduleFitFollowsScopeAndApi() {
        val sys = setOf("com.android.systemui")
        assertEquals(ModuleFit.BOTH, XposedCompat.moduleFit(ModuleFacts("m", "M", 82, listOf("com.twitter.android")), sys))
        assertEquals(ModuleFit.LSPOSED_ONLY, XposedCompat.moduleFit(ModuleFacts("m", "M", 82, listOf("android")), sys))
        assertEquals(ModuleFit.LSPOSED_ONLY, XposedCompat.moduleFit(ModuleFacts("m", "M", 82, listOf("com.android.systemui")), sys))
        assertEquals(ModuleFit.NEEDS_NEWER, XposedCompat.moduleFit(ModuleFacts("m", "M", 100, emptyList()), sys))
        assertEquals(ModuleFit.BOTH, XposedCompat.moduleFit(ModuleFacts("m", "M", 100, emptyList(), modernApi = true), sys))
    }

    @Test
    fun patchFitAndParsing() {
        assertEquals(PatchFit.PATCHED, XposedCompat.patchFit(AppFacts("a", "A", isSystem = true, isPatched = true, integritySensitive = true)))
        assertEquals(PatchFit.SYSTEM_APP, XposedCompat.patchFit(AppFacts("a", "A", true, false, false)))
        assertEquals(PatchFit.INTEGRITY_RISK, XposedCompat.patchFit(AppFacts("a", "A", false, false, true)))
        assertEquals(PatchFit.PATCHABLE, XposedCompat.patchFit(AppFacts("a", "A", false, false, false)))
        assertEquals(listOf("android", "com.a"), XposedCompat.parseScope("android\n# note\ncom.a, com.a\n bad pkg!\n"))
        assertEquals(93, XposedCompat.parseMinApi("93+"))
        assertEquals(82, XposedCompat.parseMinApi(82))
        assertNull(XposedCompat.parseMinApi(1.5))
    }
}
