package com.victorious.launch.core

import com.victorious.launch.core.fleet.FleetApp
import com.victorious.launch.core.fleet.FleetIcons
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FleetIconsTest {
    private fun app(repo: String, tag: String = "v0.4.0", id: String = "com.victorious.sms") =
        FleetApp("x", "X", repo, id, "0.4.0", 1, false, tag, null, emptyList())

    @Test
    fun urlsPointAtTheReleaseTagInTheAppsOwnRepo() {
        val urls = FleetIcons.urls(app("Victorious93/victorsms"))
        // The app's own launcher icon first: a fork's store icon can still be the upstream app's.
        assertEquals("https://raw.githubusercontent.com/Victorious93/victorsms/v0.4.0/app/src/main/res/mipmap-xxxhdpi/ic_launcher.png", urls.first())
        assertEquals(FleetIcons.CANDIDATE_PATHS.size + 2, urls.size)
        assertEquals("https://raw.githubusercontent.com/Victorious93/victorsms/HEAD/app/src/main/res/mipmap-xxxhdpi/ic_launcher.png", urls[urls.size - 2])
        assertEquals("https://raw.githubusercontent.com/Victorious93/victorsms/HEAD/fastlane/metadata/android/en-US/images/icon.png", urls.last())
        assertTrue(urls.all { FleetIcons.isAllowedIconUrl(it) })
    }

    @Test
    fun otherOwnersAndOddTagsGetNoUrls() {
        assertTrue(FleetIcons.urls(app("someone/victorsms")).isEmpty())
        assertTrue(FleetIcons.urls(app("Victorious93/victorsms", tag = "../main")).isEmpty())
        assertTrue(FleetIcons.urls(app("Victorious93/victorsms", tag = "v1?x=1")).isEmpty())
        assertFalse(FleetIcons.isAllowedIconUrl("https://evil.example/Victorious93/a.png"))
    }

    @Test
    fun onlyPngOrWebpBytesPass() {
        val png = byteArrayOf(0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte(), 13, 10, 26, 10, 0, 0, 0, 0)
        val webp = "RIFF\u0000\u0000\u0000\u0000WEBP".toByteArray(Charsets.ISO_8859_1)
        assertTrue(FleetIcons.looksLikeImage(png))
        assertTrue(FleetIcons.looksLikeImage(webp))
        assertFalse(FleetIcons.looksLikeImage("<html>404 Not Found</html>".toByteArray()))
    }

    @Test
    fun cacheKeepsHitsAWeekAndMissesADay() {
        val day = 24L * 60 * 60 * 1000
        assertTrue(FleetIcons.fresh(0, 6 * day, hit = true))
        assertFalse(FleetIcons.fresh(0, 8 * day, hit = true))
        assertFalse(FleetIcons.fresh(0, 2 * day, hit = false))
        assertEquals("v2-com.victorious.sms@v0.4.0", FleetIcons.cacheName(app("Victorious93/victorsms")))
        assertNull(FleetIcons.cacheName(app("Victorious93/victorsms", id = "a/b")))
    }
}
