package com.victorious.launch.audio

import android.content.ClipData
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.victorious.launch.theme.VictorLaunchTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

class MusicActivity : ComponentActivity() {
    private var selection by mutableStateOf<List<Uri>>(emptyList())
    private var message by mutableStateOf("")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) accept(intent)
        else selection = savedInstanceState.getStringArrayList("pending").orEmpty().map(Uri::parse)
        setContent {
            VictorLaunchTheme {
                Surface(Modifier.fillMaxSize()) { MusicScreen() }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putStringArrayList("pending", ArrayList(selection.map(Uri::toString)))
        super.onSaveInstanceState(outState)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        accept(intent)
    }

    private fun accept(source: Intent) {
        if (source.action == null) return
        selection = musicUris(source)
        message = if (selection.isEmpty()) "Choose up to $MAX_TRACKS local audio files." else ""
    }

    // Carry temporary read grants into the playback service so Back does not cut off the next track.
    private fun queue(player: Player, songs: List<MediaItem>, append: Boolean) {
        val grant = Intent(this, MusicService::class.java).apply {
            clipData = ClipData.newRawUri("Music", Uri.parse(songs.first().mediaId)).apply {
                songs.drop(1).forEach { addItem(ClipData.Item(Uri.parse(it.mediaId))) }
            }
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            startService(grant)
            if (append) player.addMediaItems(songs) else {
                player.setMediaItems(songs)
                player.prepare()
                player.play()
            }
            selection = emptyList()
            message = ""
        } catch (_: RuntimeException) {
            message = "Could not open this selection. Try choosing the files again."
        }
    }

    private fun browse() {
        val launch = listOf("ai.victorious.filemanager", "ai.victorious.filemanager.debug")
            .firstNotNullOfOrNull { packageManager.getLaunchIntentForPackage(it) }
        if (launch == null || runCatching { startActivity(launch) }.isFailure) {
            message = "VictorFiles is unavailable. Use Choose audio instead."
        }
    }

    @Composable
    private fun MusicScreen() {
        var player by remember { mutableStateOf<MediaController?>(null) }
        DisposableEffect(Unit) {
            val token = SessionToken(this@MusicActivity, ComponentName(this@MusicActivity, MusicService::class.java))
            val future = MediaController.Builder(this@MusicActivity, token).buildAsync()
            var disposed = false
            future.addListener({
                if (!disposed) runCatching { future.get() }.onSuccess { player = it }
                    .onFailure { message = "Player unavailable. Reopen Music to retry." }
            }, ContextCompat.getMainExecutor(this@MusicActivity))
            onDispose {
                disposed = true
                MediaController.releaseFuture(future)
            }
        }
        val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { picked ->
            if (picked.isNotEmpty()) {
                selection = picked.distinct().takeIf { it.size <= MAX_TRACKS }.orEmpty()
                message = if (selection.isEmpty()) "Select at most $MAX_TRACKS tracks." else ""
            }
        }
        val scope = rememberCoroutineScope()
        val library = remember { MusicLibrary(applicationContext) }
        var lists by remember { mutableStateOf<Playlists>(emptyMap()) }
        var busy by remember { mutableStateOf(false) }
        var expanded by remember { mutableStateOf(false) }
        var deleting by remember { mutableStateOf<String?>(null) }
        LaunchedEffect(Unit) {
            lists = withContext(Dispatchers.IO) { runCatching { library.load() }.getOrDefault(emptyMap()) }
        }
        fun edit(name: String, tracks: List<String>?, toggle: Boolean = false) {
            if (busy) return
            busy = true
            scope.launch {
                try {
                    lists = withContext(Dispatchers.IO) { library.change(name, tracks, toggle) }
                    message = if (tracks == null) "Removed $name" else "Updated $name"
                } catch (e: CancellationException) {
                    throw e
                } catch (_: SecurityException) {
                    message = "Temporary access only. Select the songs again with Choose audio or Scan folder before saving."
                } catch (_: IllegalArgumentException) {
                    message = "Use a new name and up to $MAX_TRACKS tracks."
                } catch (_: Exception) {
                    message = "Could not update your music library."
                } finally {
                    busy = false
                }
            }
        }
        val folder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { tree ->
            if (tree != null) scope.launch {
                busy = true
                try {
                    val found = withContext(Dispatchers.IO) { scanMusic(tree) }
                    selection = found.takeIf { it.size <= MAX_TRACKS }.orEmpty()
                    message = when {
                        found.size > MAX_TRACKS -> "Choose a folder with at most $MAX_TRACKS songs."
                        found.isEmpty() -> "No audio in this folder. Open a subfolder to scan it."
                        else -> ""
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    message = "Cannot scan that folder. Try Choose audio."
                } finally {
                    busy = false
                }
            }
        }
        deleting?.let { name ->
            AlertDialog(
                onDismissRequest = { deleting = null },
                title = { Text("Remove $name?") },
                text = { Text("Audio files will stay on your device.") },
                confirmButton = { TextButton(onClick = { edit(name, null); deleting = null }) { Text("Remove") } },
                dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } },
            )
        }
        val pending = selection
        var songs by remember(pending) { mutableStateOf<List<MediaItem>?>(null) }
        LaunchedEffect(pending) {
            songs = withContext(Dispatchers.IO) { pending.mapNotNull { readTrack(it) } }
        }
        LazyColumn(
            Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 20.dp),
            contentPadding = PaddingValues(vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Music", style = MaterialTheme.typography.headlineLarge, modifier = Modifier.weight(1f))
                    IconButton(onClick = { finish() }) { Icon(Icons.Default.Close, "Close player") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { picker.launch(arrayOf("audio/*")) }) { Text("Choose audio") }
                    OutlinedButton(onClick = { browse() }) { Text("VictorFiles") }
                }
                Row {
                    TextButton(enabled = !busy, onClick = { folder.launch(null) }) { Text("Scan folder") }
                    TextButton(onClick = { expanded = !expanded }) { Text("Library · ${lists.size}") }
                }
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (message.isNotEmpty()) Text(message, style = MaterialTheme.typography.bodyMedium)
                if (expanded && lists.isEmpty()) Text("Save the queue or tap the heart on a song to start your library.")
            }
            if (expanded) items(lists.size) { pos ->
                val name = lists.keys.elementAt(pos)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(
                        modifier = Modifier.weight(1f),
                        enabled = !busy,
                        onClick = {
                            selection = lists.getValue(name).map(Uri::parse)
                            expanded = false
                            message = ""
                        },
                    ) { Text("$name · ${lists.getValue(name).size}") }
                    IconButton(enabled = !busy, onClick = { deleting = name }) { Icon(Icons.Default.Delete, "Remove $name") }
                }
            }
            if (pending.isNotEmpty()) item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp)) {
                        val ready = songs
                        val controller = player
                        when {
                            ready == null -> Text("Reading tracks…")
                            ready.isEmpty() -> Text("No readable audio. Share the files again.")
                            else -> {
                                Text("Selected · ${ready.size}", color = MaterialTheme.colorScheme.primary)
                                ready.take(3).forEach { Text(it.mediaMetadata.title.toString(), maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                if (ready.size > 3) Text("+ ${ready.size - 3} more")
                                if (ready.size < pending.size) Text("Skipped ${pending.size - ready.size} unreadable tracks")
                                if (controller != null) Row {
                                    Button(onClick = { queue(controller, ready, false) }) { Text("Play selection") }
                                    TextButton(onClick = { queue(controller, ready, true) }) { Text("Add to queue") }
                                }
                            }
                        }
                        TextButton(onClick = { selection = emptyList() }) { Text("Dismiss") }
                    }
                }
            }
            player?.let { controller ->
                item {
                    Playback(controller, lists[FAVORITES].orEmpty().toSet(), busy,
                        onFavorite = { edit(FAVORITES, listOf(it), true) },
                        onSave = { name, ids -> edit(name, ids) },
                    )
                }
            }
        }
    }
}

private fun clock(ms: Long): String {
    val seconds = ms.coerceAtLeast(0) / 1000
    return "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"
}

@Composable
private fun Playback(
    player: Player,
    favorites: Set<String>,
    busy: Boolean,
    onFavorite: (String) -> Unit,
    onSave: (String, List<String>) -> Unit,
) {
    var version by remember { mutableIntStateOf(0) }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) { version++ }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }
    val tracks = remember(version) { List(player.mediaItemCount) { player.getMediaItemAt(it) } }
    if (tracks.isEmpty()) {
        Text("Select songs in VictorFiles, then tap Share / export → VictorLaunch Music. Or choose audio from this phone.")
        return
    }
    var naming by remember { mutableStateOf(false) }
    if (naming) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { naming = false },
            title = { Text("Save queue") },
            text = {
                Column {
                    OutlinedTextField(value = name, onValueChange = { name = it.take(60) }, singleLine = true, label = { Text("Playlist name") })
                    Text("Keeps read access to the selected files or scanned folder for later playback.")
                }
            },
            confirmButton = {
                TextButton(enabled = !busy && name.isNotBlank(), onClick = {
                    onSave(name.trim(), tracks.map { it.mediaId })
                    naming = false
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { naming = false }) { Text("Cancel") } },
        )
    }
    val index = player.currentMediaItemIndex
    val duration = player.duration.coerceAtLeast(0)
    var position by remember(index) { mutableLongStateOf(player.currentPosition) }
    var drag by remember(index) { mutableStateOf<Float?>(null) }
    LaunchedEffect(index, player.isPlaying, version) {
        do {
            position = player.currentPosition
            delay(500)
        } while (player.isPlaying)
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        MusicArtwork(player.mediaMetadata.artworkData)
        Text("NOW PLAYING", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium)
        Text(tracks.getOrNull(index)?.mediaMetadata?.title?.toString().orEmpty(), style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (player.playerError != null) Text("Cannot play this track. Skip it or choose another file.", color = MaterialTheme.colorScheme.error)
        Slider(
            value = drag ?: position.toFloat().coerceIn(0f, duration.toFloat()),
            valueRange = 0f..duration.coerceAtLeast(1).toFloat(),
            enabled = duration > 0 && player.isCurrentMediaItemSeekable,
            onValueChange = { drag = it },
            onValueChangeFinished = { drag?.let { player.seekTo(it.toLong()) }; drag = null },
        )
        Text("${clock(drag?.toLong() ?: position)} / ${clock(duration)}")
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { player.shuffleModeEnabled = !player.shuffleModeEnabled }) {
                Icon(Icons.Default.Shuffle, "Shuffle", tint = if (player.shuffleModeEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
            }
            IconButton(onClick = { player.seekToPrevious() }) { Icon(Icons.Default.SkipPrevious, "Previous") }
            FilledIconButton(onClick = {
                if (player.playWhenReady && player.playbackState != Player.STATE_ENDED && player.playerError == null) player.pause()
                else {
                    if (player.playbackState == Player.STATE_ENDED) player.seekToDefaultPosition(0)
                    if (player.playbackState == Player.STATE_IDLE) player.prepare()
                    player.play()
                }
            }) {
                if (player.playWhenReady && player.playbackState != Player.STATE_ENDED && player.playerError == null) Icon(Icons.Default.Pause, "Pause")
                else Icon(Icons.Default.PlayArrow, "Play")
            }
            IconButton(enabled = player.hasNextMediaItem(), onClick = { player.seekToNextMediaItem() }) { Icon(Icons.Default.SkipNext, "Next") }
            IconButton(onClick = { player.repeatMode = (player.repeatMode + 1) % 3 }) {
                Icon(if (player.repeatMode == Player.REPEAT_MODE_ONE) Icons.Default.RepeatOne else Icons.Default.Repeat,
                    "Repeat", tint = if (player.repeatMode != Player.REPEAT_MODE_OFF) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Queue · ${tracks.size}", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            TextButton(enabled = !busy, onClick = { naming = true }) { Text("Save queue") }
            TextButton(onClick = { player.clearMediaItems() }) { Text("Clear") }
        }
        tracks.forEachIndexed { i, track ->
            Row(Modifier.fillMaxWidth().clickable { player.seekToDefaultPosition(i); player.prepare(); player.play() }, verticalAlignment = Alignment.CenterVertically) {
                Text("${i + 1}   ${track.mediaMetadata.title}", modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    color = if (i == index) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                val favorite = track.mediaId in favorites
                IconButton(enabled = !busy, onClick = { onFavorite(track.mediaId) }) {
                    Icon(if (favorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        if (favorite) "Remove from Favorites" else "Save to Favorites",
                        tint = if (favorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                }
                IconButton(onClick = { player.removeMediaItem(i) }) { Icon(Icons.Default.Close, "Remove track ${i + 1}") }
            }
        }
    }
}
