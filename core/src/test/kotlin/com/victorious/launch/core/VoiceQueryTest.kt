package com.victorious.launch.core

import com.victorious.launch.core.command.CommandCodec
import com.victorious.launch.core.launcher.VoiceQuery
import com.victorious.launch.core.launcher.VoiceQueryParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VoiceQueryTest {
    @Test
    fun openPhrases() {
        assertEquals(VoiceQuery.Open("spotify"), VoiceQueryParser.parse("Open Spotify"))
        assertEquals(VoiceQuery.Open("camera"), VoiceQueryParser.parse("launch the camera app."))
        assertNull(VoiceQueryParser.parse("open"))
    }

    @Test
    fun commandPhrasesBecomePaletteQueries() {
        val q = VoiceQueryParser.parse("Run command logcat")
        assertEquals(VoiceQuery.Command("logcat"), q)
        val text = VoiceQueryParser.searchText(q!!)
        assertEquals(">logcat", text)
        assertEquals("logcat", CommandCodec.paletteQuery(text))
        assertEquals(">", VoiceQueryParser.searchText(VoiceQueryParser.parse("command")!!))
    }

    @Test
    fun searchAndPlainText() {
        assertEquals(VoiceQuery.Search("notes"), VoiceQueryParser.parse("search for notes"))
        assertEquals(VoiceQuery.Search("calculator"), VoiceQueryParser.parse("Calculator"))
        assertNull(VoiceQueryParser.parse("  "))
    }
}
