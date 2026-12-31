package com.victorious.launch

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import com.victorious.launch.audio.MAX_TRACKS
import com.victorious.launch.audio.MusicActivity
import com.victorious.launch.audio.MusicService
import com.victorious.launch.audio.musicUris
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class MusicImportTest {
    private val first = Uri.parse("content://ai.victorious.filemanager.files/external/1.mp3")
    private val second = Uri.parse("content://ai.victorious.filemanager.debug.files/external/2.flac")

    @Test fun acceptsSingleAndOrderedBatchWithoutDuplicates() {
        val single = Intent(Intent.ACTION_SEND).setType("audio/*").putExtra(Intent.EXTRA_STREAM, first)
        assertEquals(listOf(first), musicUris(single))
        val batch = Intent(Intent.ACTION_SEND_MULTIPLE).setType("audio/*")
            .putParcelableArrayListExtra(Intent.EXTRA_STREAM, arrayListOf(second, first, second))
        assertEquals(listOf(second, first), musicUris(batch))
        assertEquals(listOf(first), musicUris(Intent(Intent.ACTION_VIEW).setDataAndType(first, "audio/mpeg")))
    }

    @Test fun rejectsNonAudioRemoteFileAndOversizedOffers() {
        for (uri in listOf("https://example.com/song", "file:///sdcard/song", "content:/song")) {
            assertTrue(musicUris(Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse(uri), "audio/*")).isEmpty())
        }
        assertTrue(musicUris(Intent(Intent.ACTION_VIEW).setDataAndType(first, "text/plain")).isEmpty())
        val batch = Intent(Intent.ACTION_SEND_MULTIPLE).setType("audio/*")
            .putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(List(MAX_TRACKS + 1) { first }))
        assertTrue(musicUris(batch).isEmpty())
    }

    @Test fun playerIsShareTargetButServiceIsPrivate() {
        val app = RuntimeEnvironment.getApplication()
        val pm = app.packageManager
        assertFalse(pm.getServiceInfo(ComponentName(app, MusicService::class.java), 0).exported)
        for (action in listOf(Intent.ACTION_SEND, Intent.ACTION_SEND_MULTIPLE)) {
            val share = Intent(action).setType("audio/*").setPackage(app.packageName)
            assertTrue(pm.queryIntentActivities(share, 0).any { it.activityInfo.name == MusicActivity::class.java.name })
        }
    }
}
