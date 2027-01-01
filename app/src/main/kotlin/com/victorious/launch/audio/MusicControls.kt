package com.victorious.launch.audio

import android.app.Activity
import android.os.Bundle
import androidx.media3.common.Player
import com.victorious.launch.core.fleet.FleetCapabilities
import com.victorious.launch.launcher.droidCommandReady
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal data class NowPlaying(val title: String, val active: Boolean, val hasNext: Boolean)

/** The service and launcher run in the same process. Reading Home never starts a service. */
internal object MusicControls : Player.Listener {
    private var player: Player? = null
    private val current = MutableStateFlow<NowPlaying?>(null)
    val state = current.asStateFlow()

    fun attach(source: Player) {
        player?.removeListener(this)
        player = source
        source.addListener(this)
        publish(source)
    }

    fun detach(source: Player) {
        if (player !== source) return
        source.removeListener(this)
        player = null
        current.value = null
    }

    override fun onEvents(player: Player, events: Player.Events) = publish(player)

    private fun publish(source: Player) {
        if (source !== player) return
        current.value = if (source.mediaItemCount == 0) null else NowPlaying(
            source.mediaMetadata.title?.toString()?.takeIf { it.isNotBlank() } ?: "Music",
            source.playWhenReady && source.playbackState != Player.STATE_ENDED && source.playerError == null,
            source.hasNextMediaItem(),
        )
    }

    fun applyCommand(command: String?): Int {
        val source = player ?: return EMPTY
        if (source.mediaItemCount == 0) return EMPTY
        when (command) {
            "PLAY" -> {
                if (source.playbackState == Player.STATE_ENDED) source.seekToDefaultPosition(0)
                if (source.playbackState == Player.STATE_IDLE) source.prepare()
                source.play()
            }
            "PAUSE" -> source.pause()
            "NEXT" -> if (source.hasNextMediaItem()) source.seekToNextMediaItem() else return END
            "PREVIOUS" -> source.seekToPrevious()
            else -> return Activity.RESULT_CANCELED
        }
        return Activity.RESULT_OK
    }

    const val EMPTY = Activity.RESULT_FIRST_USER
    const val END = Activity.RESULT_FIRST_USER + 1
}

/** Requires startActivityForResult. Do not accept caller identity, URLs or media IDs in extras. */
class MusicCommandActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            if (savedInstanceState != null || callingPackage != FleetCapabilities.DROIDCOMMAND) return
            if (!droidCommandReady(this)) return
            val command = when (intent.action) {
                "com.victorious.launch.music.PLAY" -> "PLAY"
                "com.victorious.launch.music.PAUSE" -> "PAUSE"
                "com.victorious.launch.music.NEXT" -> "NEXT"
                "com.victorious.launch.music.PREVIOUS" -> "PREVIOUS"
                else -> return
            }
            setResult(MusicControls.applyCommand(command))
        } finally {
            finish()
        }
    }
}
