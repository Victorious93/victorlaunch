package com.victorious.launch.test

import android.content.ComponentName
import android.net.Uri
import android.os.SystemClock
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.victorious.launch.audio.MusicControls
import com.victorious.launch.audio.MusicService
import com.victorious.launch.audio.MusicLibrary
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.TimeUnit

@RunWith(AndroidJUnit4::class)
class MusicSessionTest {
    @Test fun cannotSaveUnpersistableShareOrLeavePartialPlaylist() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val library = MusicLibrary(context)
        val before = library.load()
        val name = "No grant ${System.nanoTime()}"
        val error = runBlocking {
            runCatching {
                library.change(name, listOf("content://ai.victorious.filemanager.files/external/ungranted.mp3"))
            }.exceptionOrNull()
        }
        assertTrue("Expected Android to refuse an ungranted URI", error is SecurityException)
        assertEquals(before, library.load())
    }

    @Test fun preparesAndSeeksSilentQueueThroughPrivateService() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val file = File.createTempFile("silence", ".wav", context.cacheDir)
        // One second of zero PCM samples at 8 kHz, mono, 16 bit.
        val wav = ByteBuffer.allocate(16044).order(ByteOrder.LITTLE_ENDIAN)
        wav.put("RIFF".toByteArray()).putInt(16036).put("WAVEfmt ".toByteArray())
        wav.putInt(16).putShort(1).putShort(1).putInt(8000).putInt(16000).putShort(2).putShort(16)
        wav.put("data".toByteArray()).putInt(16000)
        file.writeBytes(wav.array())
        val token = SessionToken(context, ComponentName(context, MusicService::class.java))
        val future = MediaController.Builder(context, token).setApplicationLooper(context.mainLooper).buildAsync()
        try {
            val player = future.get(20, TimeUnit.SECONDS)
            val item = MediaItem.fromUri(Uri.fromFile(file))
            instrumentation.runOnMainSync {
                player.pause()
                player.setMediaItems(listOf(item, item))
                player.prepare()
            }
            val deadline = SystemClock.elapsedRealtime() + 15000
            var ready = false
            while (!ready && SystemClock.elapsedRealtime() < deadline) {
                SystemClock.sleep(100)
                instrumentation.runOnMainSync { ready = player.playbackState == Player.STATE_READY }
            }
            assertTrue("Music service did not prepare the WAV queue", ready)
            instrumentation.runOnMainSync {
                assertEquals(2, player.mediaItemCount)
                assertEquals(1000L, player.duration)
                assertTrue(MusicControls.state.value?.hasNext == true)
                assertEquals(android.app.Activity.RESULT_CANCELED, MusicControls.applyCommand("DELETE"))
                assertEquals(android.app.Activity.RESULT_OK, MusicControls.applyCommand("NEXT"))
                assertEquals(MusicControls.END, MusicControls.applyCommand("NEXT"))
                assertEquals(android.app.Activity.RESULT_OK, MusicControls.applyCommand("PAUSE"))
            }
            val until = SystemClock.elapsedRealtime() + 5000
            var moved = false
            while (!moved && SystemClock.elapsedRealtime() < until) {
                SystemClock.sleep(50)
                instrumentation.runOnMainSync { moved = player.currentMediaItemIndex == 1 }
            }
            instrumentation.runOnMainSync {
                assertEquals(1, player.currentMediaItemIndex)
                player.clearMediaItems()
            }
        } finally {
            instrumentation.runOnMainSync { MediaController.releaseFuture(future) }
            file.delete()
        }
    }
}
