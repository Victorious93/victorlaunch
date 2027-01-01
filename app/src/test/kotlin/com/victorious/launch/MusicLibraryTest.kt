package com.victorious.launch

import android.app.Application
import android.net.Uri
import android.provider.DocumentsContract
import com.victorious.launch.audio.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class MusicLibraryTest {
    @Test fun retainsOrderAndRepeatedTracks() {
        val lists = mapOf("Night drive" to listOf("b", "a", "b"), FAVORITES to listOf("a"))
        assertEquals(lists, decodeLists(encodeLists(lists)))
    }

    @Test fun mapsFolderChildrenToOneGrantAndLeavesSingleDocumentsAlone() {
        val tree = DocumentsContract.buildTreeDocumentUri("example.provider", "primary:Music")
        val song = DocumentsContract.buildDocumentUriUsingTree(tree, "primary:Music/song.mp3")
        assertEquals(tree, grantFor(song))
        val single = Uri.parse("content://example.provider/document/song")
        assertEquals(single, grantFor(single))
    }

    @Test fun refusesOversizedAndNonContentListsWithoutSaving() {
        val library = MusicLibrary(RuntimeEnvironment.getApplication())
        runBlocking {
            assertTrue(runCatching { library.change("Too many", List(MAX_TRACKS + 1) { "content://provider/track" }) }.isFailure)
            assertTrue(runCatching { library.change("Invalid", listOf("file:///track.mp3")) }.isFailure)
            assertTrue(library.load().isEmpty())
        }
    }
}
