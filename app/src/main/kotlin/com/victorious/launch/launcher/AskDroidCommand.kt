package com.victorious.launch.launcher

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.victorious.launch.core.fleet.DroidCommandAssist
import com.victorious.launch.core.fleet.FleetCapabilities
import com.victorious.launch.core.fleet.FleetFeature
import com.victorious.launch.fleet.FleetCapabilityResolver
import com.victorious.launch.theme.LocalFleetColors

/** True when the DroidCommand assistant add-on is on and a DroidCommand with a pinned signature can take a question. */
fun droidCommandReady(context: Context): Boolean =
    com.victorious.launch.addons.AddOnRuntime.isOn(context, com.victorious.launch.core.addons.AddOnId.ASSISTANT) &&
        FleetCapabilityResolver.handoffPackage(context, FleetFeature.ASSISTANT) == FleetCapabilities.DROIDCOMMAND

/**
 * Ask DroidCommand: the question goes to DroidCommand's COMPANION_ASSIST screen, which asks the
 * user to allow it, runs the model and returns the answer. VictorLaunch holds no AI code, key
 * or network access for this; it only re-checks DroidCommand's signature right before sending.
 */
@Composable
fun AskDroidCommandDialog(
    activity: Activity,
    initial: String,
    onDismiss: () -> Unit,
) {
    val colors = LocalFleetColors.current
    var question by remember { mutableStateOf(initial) }
    var outcome by remember { mutableStateOf<DroidCommandAssist.Outcome?>(null) }
    var waiting by remember { mutableStateOf(false) }
    val launcher =
        rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            waiting = false
            outcome =
                DroidCommandAssist.parse(
                    result.resultCode == Activity.RESULT_OK,
                    result.data?.getStringExtra(DroidCommandAssist.EXTRA_RESULT_JSON),
                )
        }

    fun send() {
        val json = DroidCommandAssist.request(question) ?: return
        if (!droidCommandReady(activity)) {
            outcome = DroidCommandAssist.Outcome.Failed("DroidCommand isn't installed, or its signature doesn't match, so nothing was sent.")
            return
        }
        val intent =
            Intent(DroidCommandAssist.ACTION)
                .setPackage(FleetCapabilities.DROIDCOMMAND)
                .putExtra(DroidCommandAssist.EXTRA_REQUEST_JSON, json)
        try {
            waiting = true
            outcome = null
            launcher.launch(intent)
        } catch (_: ActivityNotFoundException) {
            waiting = false
            outcome = DroidCommandAssist.Outcome.Failed("This DroidCommand build can't take questions from VictorLaunch yet.")
        } catch (_: SecurityException) {
            waiting = false
            outcome = DroidCommandAssist.Outcome.Failed("DroidCommand refused the request.")
        }
    }

    val answer = (outcome as? DroidCommandAssist.Outcome.Answer)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Ask DroidCommand") },
        text = {
            Column(Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = question,
                    onValueChange = { question = it },
                    label = { Text("Your question") },
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 4,
                )
                Text(
                    "DroidCommand asks you to allow each question and answers with the model you set up there.",
                    color = colors.muted,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 6.dp),
                )
                when (val o = outcome) {
                    is DroidCommandAssist.Outcome.Answer ->
                        Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState()).padding(top = 10.dp)) {
                            SelectionContainer { Text(o.text, color = colors.onBackground, fontSize = 14.sp) }
                            o.model?.let { Text("Model: $it", color = colors.muted, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp)) }
                        }
                    is DroidCommandAssist.Outcome.Failed ->
                        Text(o.message, color = colors.stale, fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp))
                    DroidCommandAssist.Outcome.Declined ->
                        Text("Not sent. You can ask again.", color = colors.muted, fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp))
                    null -> if (waiting) Text("Waiting for DroidCommand…", color = colors.muted, fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { send() }, enabled = !waiting && question.isNotBlank()) {
                Text(if (outcome == null) "Ask" else "Ask again", color = colors.primary)
            }
        },
        dismissButton = {
            if (answer != null) {
                TextButton(onClick = {
                    val cm = activity.getSystemService(ClipboardManager::class.java)
                    cm?.setPrimaryClip(ClipData.newPlainText("DroidCommand answer", answer.text))
                }) { Text("Copy", color = colors.primary) }
            } else {
                TextButton(onClick = onDismiss) { Text("Close", color = colors.muted) }
            }
        },
    )
}
