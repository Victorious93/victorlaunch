package com.victorious.launch.core.fleet

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

/**
 * VictorLaunch's side of droidcommand-AI's COMPANION_ASSIST contract v1 (see that repo's
 * `core-security/.../InboundEntryPoints.kt`). VictorLaunch only sends the question and shows
 * the answer: DroidCommand checks VictorLaunch's cert, asks the user to allow each request,
 * picks the model and does all the AI work. This path never runs tools or commands.
 */
object DroidCommandAssist {
    const val ACTION = "ai.droidcommand.action.COMPANION_ASSIST"
    const val EXTRA_REQUEST_JSON = "ai.droidcommand.extra.REQUEST_JSON"
    const val EXTRA_RESULT_JSON = "ai.droidcommand.extra.RESULT_JSON"
    const val CAPABILITY = "companion.assist.victorlaunch"
    const val MAX_PROMPT_CHARS = 60_000

    /** The request JSON, or null when the question is blank or over DroidCommand's limit. */
    fun request(question: String): String? {
        val q = question.trim()
        if (q.isEmpty() || q.length > MAX_PROMPT_CHARS) return null
        return JsonObject(
            mapOf(
                "v" to JsonPrimitive(1),
                "task" to JsonPrimitive("assist"),
                "capability" to JsonPrimitive(CAPABILITY),
                "prompt" to JsonPrimitive(q),
            ),
        ).toString()
    }

    /** The question for "Ask DroidCommand about this app". Names only the app and its package. */
    fun aboutAppPrompt(label: String, packageName: String): String {
        val name = label.trim().ifEmpty { packageName }.take(120)
        return "What is the Android app \"$name\" (package $packageName)? In a few sentences, say what it " +
            "does and which permissions or settings are worth checking."
    }

    sealed class Outcome {
        data class Answer(val text: String, val model: String?) : Outcome()

        data class Failed(val message: String) : Outcome()

        /** The user tapped Deny or Back, or DroidCommand refused the caller. */
        data object Declined : Outcome()
    }

    /** Reads DroidCommand's reply. [ok] is false when the activity returned RESULT_CANCELED. */
    fun parse(ok: Boolean, resultJson: String?): Outcome {
        if (!ok) return Outcome.Declined
        val obj =
            try {
                Json.parseToJsonElement(resultJson ?: return Outcome.Failed("DroidCommand sent no answer.")) as? JsonObject
            } catch (_: Exception) {
                null
            } ?: return Outcome.Failed("DroidCommand's answer could not be read.")
        val success = obj["ok"]?.jsonPrimitive?.booleanOrNull == true
        if (!success) {
            val error = obj["error"]?.jsonPrimitive?.contentOrNull
            return Outcome.Failed(
                when (error) {
                    "unknown_model" -> "DroidCommand doesn't have that model set up."
                    null, "" -> "DroidCommand couldn't answer."
                    else -> "DroidCommand couldn't answer: $error"
                },
            )
        }
        val text = obj["text"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        if (text.isEmpty()) return Outcome.Failed("DroidCommand sent an empty answer.")
        return Outcome.Answer(text, obj["model_used"]?.jsonPrimitive?.contentOrNull)
    }
}
