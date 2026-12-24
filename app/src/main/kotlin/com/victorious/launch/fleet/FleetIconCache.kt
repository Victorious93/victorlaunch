package com.victorious.launch.fleet

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.victorious.launch.core.fleet.FleetApp
import com.victorious.launch.core.fleet.FleetIcons
import com.victorious.launch.ui.PackageIcon
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Fetches and caches icons for fleet apps that aren't installed (see [FleetIcons] for where they
 * come from). Plain GETs to raw.githubusercontent.com with no redirects; nothing about you is sent.
 */
object FleetIconCache {
    private const val TIMEOUT_MS = 10_000

    private fun dir(context: Context): File = File(context.cacheDir, "fleet-icons").apply { mkdirs() }

    /** The cached or freshly fetched icon file, or null (and a miss is remembered for a day). */
    fun icon(context: Context, app: FleetApp, nowMs: Long = System.currentTimeMillis()): File? {
        val name = FleetIcons.cacheName(app) ?: return null
        val hit = File(dir(context), "$name.img")
        val miss = File(dir(context), "$name.miss")
        if (hit.exists() && FleetIcons.fresh(hit.lastModified(), nowMs, hit = true)) return hit
        if (miss.exists() && FleetIcons.fresh(miss.lastModified(), nowMs, hit = false)) return null
        for (url in FleetIcons.urls(app)) {
            val bytes = runCatching { fetch(url) }.getOrNull() ?: continue
            if (!FleetIcons.looksLikeImage(bytes)) continue
            if (BitmapFactory.decodeByteArray(bytes, 0, bytes.size) == null) continue
            hit.writeBytes(bytes)
            miss.delete()
            return hit
        }
        miss.writeText(nowMs.toString())
        miss.setLastModified(nowMs)
        return null
    }

    private fun fetch(url: String): ByteArray? {
        if (!FleetIcons.isAllowedIconUrl(url)) return null
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.instanceFollowRedirects = false
            conn.connectTimeout = TIMEOUT_MS
            conn.readTimeout = TIMEOUT_MS
            conn.setRequestProperty("User-Agent", "VictorLaunch")
            if (conn.responseCode != 200) return null
            if (conn.contentLengthLong > FleetIcons.MAX_BYTES) return null
            conn.inputStream.use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buf = ByteArray(16 * 1024)
                var total = 0L
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    total += n
                    if (total > FleetIcons.MAX_BYTES) return null
                    out.write(buf, 0, n)
                }
                return out.toByteArray()
            }
        } finally {
            conn.disconnect()
        }
    }
}

/** An installed app's own icon; otherwise its icon from its repo; otherwise the letter tile. */
@Composable
fun FleetAppIcon(app: FleetApp, installed: Boolean, size: Dp = 44.dp) {
    val context = LocalContext.current
    var remote by remember(app.applicationId, app.releaseTag) { mutableStateOf<ImageBitmap?>(null) }
    if (!installed) {
        LaunchedEffect(app.applicationId, app.releaseTag) {
            remote =
                withContext(Dispatchers.IO) {
                    runCatching {
                        FleetIconCache.icon(context, app)?.let { f -> BitmapFactory.decodeFile(f.path)?.asImageBitmap() }
                    }.getOrNull()
                }
        }
    }
    val bitmap = remote
    if (!installed && bitmap != null) {
        Image(bitmap, contentDescription = null, modifier = Modifier.size(size).clip(RoundedCornerShape(size / 3.5f)))
    } else {
        PackageIcon(app.applicationId, app.name, size = size)
    }
}
