package com.victorious.launch.core

import com.victorious.launch.core.fleet.DroidCommandAssist
import com.victorious.launch.core.fleet.DroidCommandAssist.Outcome
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DroidCommandAssistTest {
    @Test
    fun requestMatchesContractV1() {
        val obj = Json.parseToJsonElement(DroidCommandAssist.request("  what's on today?  ")!!).jsonObject
        assertEquals("1", obj.getValue("v").jsonPrimitive.content)
        assertEquals("assist", obj.getValue("task").jsonPrimitive.content)
        assertEquals("companion.assist.victorlaunch", obj.getValue("capability").jsonPrimitive.content)
        assertEquals("what's on today?", obj.getValue("prompt").jsonPrimitive.content)
        assertEquals(4, obj.size)
    }

    @Test
    fun blankOrTooLongIsNotSent() {
        assertNull(DroidCommandAssist.request("   "))
        assertNull(DroidCommandAssist.request("x".repeat(DroidCommandAssist.MAX_PROMPT_CHARS + 1)))
    }

    @Test
    fun answerIsRead() {
        assertEquals(
            Outcome.Answer("Hi", "local:qwen"),
            DroidCommandAssist.parse(true, """{"v":1,"ok":true,"text":" Hi ","model_used":"local:qwen"}"""),
        )
    }

    @Test
    fun aboutAppNamesOnlyTheApp() {
        val p = DroidCommandAssist.aboutAppPrompt("Signal", "org.thoughtcrime.securesms")
        org.junit.Assert.assertTrue(p.contains("\"Signal\""))
        org.junit.Assert.assertTrue(p.contains("org.thoughtcrime.securesms"))
        org.junit.Assert.assertTrue(DroidCommandAssist.aboutAppPrompt("  ", "com.example").contains("\"com.example\""))
        // The prompt fits DroidCommand's limit, so the dialog can always send it.
        org.junit.Assert.assertNotNull(DroidCommandAssist.request(DroidCommandAssist.aboutAppPrompt("x".repeat(500), "com.example")))
    }

    @Test
    fun cancelIsDeclined() {
        assertEquals(Outcome.Declined, DroidCommandAssist.parse(false, null))
    }

    @Test
    fun errorsAndJunkFailPlainly() {
        assertEquals(Outcome.Failed("DroidCommand doesn't have that model set up."), DroidCommandAssist.parse(true, """{"v":1,"ok":false,"error":"unknown_model"}"""))
        assertEquals(Outcome.Failed("DroidCommand's answer could not be read."), DroidCommandAssist.parse(true, "not json"))
        assertEquals(Outcome.Failed("DroidCommand sent no answer."), DroidCommandAssist.parse(true, null))
        assertEquals(Outcome.Failed("DroidCommand sent an empty answer."), DroidCommandAssist.parse(true, """{"ok":true,"text":""}"""))
    }
}
