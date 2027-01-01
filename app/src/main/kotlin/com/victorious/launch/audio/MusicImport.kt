package com.victorious.launch.audio

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Process
import android.provider.OpenableColumns
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata

internal const val MAX_TRACKS = 200

@Suppress("DEPRECATION")
internal fun musicUris(source: Intent): List<Uri> = runCatching {
    if (source.type?.startsWith("audio/") != true) return emptyList()
    val items = when (source.action) {
        Intent.ACTION_VIEW -> listOfNotNull(source.data)
        Intent.ACTION_SEND -> listOfNotNull(source.getParcelableExtra<Uri>(Intent.EXTRA_STREAM))
        Intent.ACTION_SEND_MULTIPLE -> source.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM).orEmpty()
        else -> emptyList()
    }
    if (items.size > MAX_TRACKS) return emptyList()
    items.filter { it.scheme == "content" && !it.authority.isNullOrBlank() }.distinct()
}.getOrDefault(emptyList())

internal fun Context.readTrack(uri: Uri): MediaItem? = runCatching {
    if (uri.scheme != "content" || checkUriPermission(
            uri, Process.myPid(), Process.myUid(), Intent.FLAG_GRANT_READ_URI_PERMISSION,
        ) != PackageManager.PERMISSION_GRANTED
    ) return null
    val type = contentResolver.getType(uri)
    if (type != null && !type.startsWith("audio/") && type != "application/octet-stream") return null
    val title = contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
        ?.use { if (it.moveToFirst()) it.getString(0) else null }
        ?.take(160)?.takeIf { it.isNotBlank() } ?: "Audio track"
    MediaItem.Builder().setUri(uri).setMediaId(uri.toString())
        .setMediaMetadata(MediaMetadata.Builder().setTitle(title).build()).build()
}.getOrNull()
