package com.victorious.launch.audio

import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.victorious.launch.theme.LocalFleetColors

@Composable
internal fun MusicMiniPlayer() {
    val playing by MusicControls.state.collectAsStateWithLifecycle()
    val track = playing ?: return
    val context = LocalContext.current
    val colors = LocalFleetColors.current
    Surface(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp),
        color = colors.surface,
        contentColor = colors.onBackground,
        shape = RoundedCornerShape(20.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f).clickable {
                    context.startActivity(Intent(context, MusicActivity::class.java))
                }.padding(start = 12.dp).heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Default.MusicNote, "Open player", tint = colors.primary)
                Text(track.title, Modifier.padding(start = 6.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            IconButton(onClick = { MusicControls.applyCommand("PREVIOUS") }) {
                Icon(Icons.Default.SkipPrevious, "Previous track")
            }
            IconButton(onClick = { MusicControls.applyCommand(if (track.active) "PAUSE" else "PLAY") }) {
                Icon(if (track.active) Icons.Default.Pause else Icons.Default.PlayArrow,
                    if (track.active) "Pause music" else "Play music", tint = colors.primary)
            }
            IconButton(enabled = track.hasNext, onClick = { MusicControls.applyCommand("NEXT") }) {
                Icon(Icons.Default.SkipNext, "Next track")
            }
        }
    }
}
