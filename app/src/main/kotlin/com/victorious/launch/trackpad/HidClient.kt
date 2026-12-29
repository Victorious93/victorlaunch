package com.victorious.launch.trackpad

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.DeadObjectException
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import android.os.RemoteException
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.victorious.launch.core.trackpad.HidMessage
import com.victorious.launch.core.trackpad.HidProtocol
import com.victorious.launch.core.trackpad.HidStatus
import com.victorious.launch.security.SigningCerts

/**
 * Binds to Victorious Keyboard's HID Messenger service and sends trackpad input to it.
 *
 * Before binding, the keyboard's signing certificate is checked against the pinned SHA-256
 * ([HidProtocol.isTrustedKeyboard]). If the keyboard isn't installed, isn't trusted, or doesn't
 * offer the service yet, [status] stays "not connected" and nothing is sent. Typed text is never
 * logged.
 */
class HidClient(context: Context) {
    private val app = context.applicationContext
    private val main = Handler(Looper.getMainLooper())

    var status: HidStatus by mutableStateOf(HidStatus.NOT_BOUND)
        private set

    private var remote: Messenger? = null
    private var bound = false
    private var wantBound = false

    private val replies =
        Messenger(
            Handler(Looper.getMainLooper()) { msg ->
                if (msg.what == HidProtocol.MSG_STATUS) {
                    val b: Bundle? = msg.data
                    status =
                        HidStatus.parse(
                            runCatching { b?.getString(HidProtocol.KEY_TRANSPORT) }.getOrNull(),
                            (runCatching { b?.getBoolean(HidProtocol.KEY_CONNECTED, false) }.getOrNull() ?: false),
                            (runCatching { b?.getBoolean(HidProtocol.KEY_ENABLED, false) }.getOrNull() ?: false),
                        )
                }
                true
            },
        )

    private val connection =
        object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
                if (binder == null) {
                    markDisconnected()
                    return
                }
                remote = Messenger(binder)
                status = HidStatus.NOT_BOUND.copy(bound = true)
                requestStatus()
            }

            override fun onServiceDisconnected(name: ComponentName?) {
                // The keyboard process died; Android reconnects on its own if it comes back.
                remote = null
                status = HidStatus.NOT_BOUND
            }

            override fun onBindingDied(name: ComponentName?) {
                unbindQuietly()
                remote = null
                status = HidStatus.NOT_BOUND
                if (wantBound) main.postDelayed({ bind() }, 1_000)
            }

            override fun onNullBinding(name: ComponentName?) {
                unbindQuietly()
                remote = null
                status = HidStatus.NOT_BOUND
            }
        }

    /** Bind if a trusted keyboard offers the service. Safe to call again (for example on resume). */
    fun bind() {
        wantBound = true
        if (bound) {
            if (remote != null) requestStatus()
            return
        }
        val pkg = trustedPackage() ?: run {
            status = HidStatus.NOT_BOUND
            return
        }
        val intent = Intent(HidProtocol.ACTION).setPackage(pkg)
        bound =
            try {
                app.bindService(intent, connection, Context.BIND_AUTO_CREATE)
            } catch (_: SecurityException) {
                false
            }
        if (!bound) status = HidStatus.NOT_BOUND
    }

    fun unbind() {
        wantBound = false
        unbindQuietly()
        remote = null
        status = HidStatus.NOT_BOUND
    }

    private fun unbindQuietly() {
        if (bound) runCatching { app.unbindService(connection) }
        bound = false
    }

    private fun markDisconnected() {
        remote = null
        status = HidStatus.NOT_BOUND
    }

    /** Installed keyboard packages with their signing certs, release first. */
    private fun trustedPackage(): String? {
        val pm = app.packageManager
        val found = LinkedHashMap<String, List<String>>()
        for (pkg in HidProtocol.PACKAGES) {
            val installed =
                try {
                    pm.getApplicationInfo(pkg, 0)
                    true
                } catch (_: PackageManager.NameNotFoundException) {
                    false
                }
            if (installed) found[pkg] = SigningCerts.forPackage(pm, pkg)
        }
        return HidProtocol.choosePackage(found)
    }

    fun requestStatus() {
        val target = remote ?: return
        val msg = Message.obtain(null, HidProtocol.MSG_STATUS)
        msg.replyTo = replies
        try {
            target.send(msg)
        } catch (_: DeadObjectException) {
            lost()
        } catch (_: RemoteException) {
            lost()
        }
    }

    /**
     * Sends input, but only while the keyboard reports a connected PC and the link switched on.
     * Returns true if it was sent.
     */
    fun send(message: HidMessage): Boolean {
        if (message is HidMessage.StatusRequest) {
            requestStatus()
            return true
        }
        if (!status.canSend) return false
        val target = remote ?: return false
        val msg = Message.obtain(null, message.what)
        val data = Bundle()
        for ((k, v) in message.fields) {
            when (v) {
                is Int -> data.putInt(k, v)
                is Boolean -> data.putBoolean(k, v)
                is String -> data.putString(k, v)
            }
        }
        msg.data = data
        return try {
            target.send(msg)
            true
        } catch (_: DeadObjectException) {
            lost()
            false
        } catch (_: RemoteException) {
            lost()
            false
        }
    }

    private fun lost() {
        unbindQuietly()
        remote = null
        status = HidStatus.NOT_BOUND
        if (wantBound) main.postDelayed({ bind() }, 1_000)
    }
}
