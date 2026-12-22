package com.victorious.launch.core

import com.victorious.launch.core.share.ShareForward
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShareForwardTest {
    private val own = "com.victorious.launch"

    @Test
    fun onlyPlainSharesAreForwarded() {
        assertTrue(ShareForward.isShareAction("android.intent.action.SEND"))
        assertTrue(ShareForward.isShareAction("android.intent.action.SEND_MULTIPLE"))
        assertFalse(ShareForward.isShareAction("android.intent.action.VIEW"))
        assertFalse(ShareForward.isShareAction("android.intent.action.CALL"))
        assertFalse(ShareForward.isShareAction(null))
    }

    @Test
    fun otherAppsContentIsForwarded() {
        assertTrue(ShareForward.isForwardableStream("content", "com.google.android.apps.photos.contentprovider", own))
        assertTrue(ShareForward.isForwardableStream("CONTENT", "media", own))
    }

    @Test
    fun ownProvidersFilesAndOddAuthoritiesAreNot() {
        assertFalse(ShareForward.isForwardableStream("content", "com.victorious.launch.theme", own))
        assertFalse(ShareForward.isForwardableStream("content", "com.victorious.launch.shizuku", own))
        assertFalse(ShareForward.isForwardableStream("content", "COM.VICTORIOUS.LAUNCH", own))
        assertFalse(ShareForward.isForwardableStream("content", "0@com.victorious.launch.theme", own))
        assertFalse(ShareForward.isForwardableStream("content", "rikka.shizuku", own, listOf("rikka.shizuku")))
        assertFalse(ShareForward.isForwardableStream("file", null, own))
        assertFalse(ShareForward.isForwardableStream("content", "", own))
        assertFalse(ShareForward.isForwardableStream(null, "media", own))
        // A look-alike that only starts with our package name, without the dot, is someone else's.
        assertTrue(ShareForward.isForwardableStream("content", "com.victorious.launcher2", own))
    }
}
