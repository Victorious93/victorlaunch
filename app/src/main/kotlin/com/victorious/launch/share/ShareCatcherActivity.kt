package com.victorious.launch.share

import android.app.Activity
import android.content.ClipData
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.LinearLayout
import android.widget.TextView
import com.victorious.launch.VictorLaunchApp
import com.victorious.launch.core.share.ShareForward
import com.victorious.launch.core.share.ShareTargetState
import com.victorious.launch.security.SafeExtras

class ShareCatcherActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val settings = VictorLaunchApp.instance.settings
        FleetSharePublisher.publish(this, settings)
        // Exported: the intent may come from any app. Only a plain share goes any further.
        val incoming = intent
        if (!ShareForward.isShareAction(incoming?.action)) {
            finish()
            return
        }
        val forced = SafeExtras.string(incoming, FleetSharePublisher.EXTRA_TARGET)
        val rows = FleetSharePublisher.statuses(this, settings)
        val ready = rows.filter { it.state == ShareTargetState.READY }
        val match = ready.firstOrNull { it.spec.id == forced }
        if (match?.installedPackage != null) {
            forward(incoming, match.installedPackage!!)
            finish()
            return
        }
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val title = TextView(this)
        title.text = "Share to a verified fleet app"
        title.setTextColor(0xFFE840FF.toInt())
        root.addView(title)
        if (ready.isEmpty()) {
            val empty = TextView(this)
            empty.text = "No installed fleet app has a matching package+cert pin. Settings → Share targets to trust an installed app."
            empty.setTextColor(0xFF9AA3B5.toInt())
            root.addView(empty)
        } else {
            ready.forEach { row ->
                val btn = TextView(this)
                btn.text = row.spec.label
                btn.setPadding(24, 24, 24, 24)
                btn.setTextColor(0xFF00E5FF.toInt())
                btn.setOnClickListener {
                    forward(incoming, row.installedPackage!!)
                    finish()
                }
                root.addView(btn)
            }
        }
        // Android 15 draws this window edge to edge: keep the list clear of the status bar, the
        // navigation buttons and a cutout (a no-op on Android 14 and older).
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val bars =
                insets.getInsets(
                    androidx.core.view.WindowInsetsCompat.Type.systemBars() or androidx.core.view.WindowInsetsCompat.Type.displayCutout(),
                )
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        setContentView(root)
    }

    private fun forward(incoming: Intent, packageName: String) {
        val send =
            try {
                cleanShare(incoming)
            } catch (_: RuntimeException) {
                null
            } ?: return
        send.setPackage(packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            startActivity(send)
        } catch (_: Exception) {
            val fallback = packageManager.getLaunchIntentForPackage(packageName)
            if (fallback != null) startActivity(fallback)
        }
    }

    /**
     * A fresh share intent with only the shared text and other apps' content URIs. The incoming
     * intent's own flags, component, selector and other extras are not carried over, so a caller
     * can't make VictorLaunch grant its own providers or start anything but a share.
     */
    private fun cleanShare(incoming: Intent): Intent? {
        val action = incoming.action ?: return null
        val out = Intent(action)
        incoming.type?.let { out.type = it }
        val textExtras = incoming.extras
        ShareForward.TEXT_EXTRAS.forEach { key ->
            textExtras?.getCharSequence(key)?.let { out.putExtra(key, it) }
        }
        val ownAuthorities = ownProviderAuthorities()
        fun ok(uri: Uri?): Boolean = uri != null && ShareForward.isForwardableStream(uri.scheme, uri.authority, packageName, ownAuthorities)
        val streams =
            if (action == ShareForward.ACTION_SEND_MULTIPLE) {
                streamList(incoming).filter(::ok)
            } else {
                listOfNotNull(streamOne(incoming)?.takeIf(::ok))
            }
        if (streams.isNotEmpty()) {
            if (action == ShareForward.ACTION_SEND_MULTIPLE) {
                out.putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(streams))
            } else {
                out.putExtra(Intent.EXTRA_STREAM, streams.first())
            }
            val clip = ClipData.newRawUri(null, streams.first())
            streams.drop(1).forEach { clip.addItem(ClipData.Item(it)) }
            out.clipData = clip
            out.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        if (streams.isEmpty() && ShareForward.TEXT_EXTRAS.none { out.hasExtra(it) }) return null
        return out
    }

    private fun streamOne(incoming: Intent): Uri? =
        if (Build.VERSION.SDK_INT >= 33) {
            incoming.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            incoming.getParcelableExtra(Intent.EXTRA_STREAM)
        }

    private fun streamList(incoming: Intent): List<Uri> =
        if (Build.VERSION.SDK_INT >= 33) {
            incoming.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
        } else {
            @Suppress("DEPRECATION")
            incoming.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM).orEmpty()
        }

    private fun ownProviderAuthorities(): List<String> =
        try {
            @Suppress("DEPRECATION")
            packageManager.getPackageInfo(packageName, PackageManager.GET_PROVIDERS).providers.orEmpty()
                .flatMap { it.authority.orEmpty().split(';') }
                .filter { it.isNotBlank() }
        } catch (_: Exception) {
            emptyList()
        }
}
