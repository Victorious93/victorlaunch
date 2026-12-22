package com.victorious.launch

import android.app.Application
import android.content.ContentValues
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.Signature
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.os.Messenger
import com.victorious.launch.bridge.BridgeService
import com.victorious.launch.core.protocol.ErrorCategory
import com.victorious.launch.core.protocol.Protocol
import com.victorious.launch.core.theme.FleetThemeContract
import com.victorious.launch.prefs.AppSettings
import com.victorious.launch.security.SigningCerts
import com.victorious.launch.theme.FleetThemeProvider
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowBinder

/**
 * The two parts of VictorLaunch other apps can reach: the fleet theme provider and the bridge
 * Messenger. Both must refuse an unknown package and a package whose signing cert doesn't match,
 * even when it borrows a trusted package name, and must still serve a paired caller.
 *
 * SDK 27 keeps signing certs on PackageInfo.signatures, which Robolectric installs directly.
 * A plain Application stands in for VictorLaunchApp so Shizuku, WorkManager and the network
 * monitor don't start; only VictorLaunchApp.instance and its settings are filled in.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [27], application = Application::class)
class ExportedSurfacesTest {
    private lateinit var context: Application
    private lateinit var settings: AppSettings

    private val strangerCert = byteArrayOf(1, 2, 3, 4, 5, 6, 7, 8)
    private val friendCert = byteArrayOf(9, 9, 9, 9, 9, 9, 9, 9)
    private val uriCurrent = Uri.parse(FleetThemeContract.contentUri())

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        settings = AppSettings(context)
        val app = VictorLaunchApp()
        VictorLaunchApp::class.java.getDeclaredField("settings").apply { isAccessible = true }.set(app, settings)
        VictorLaunchApp::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, app)
        install("com.example.stranger", strangerCert, uid = 10_101)
        // Borrows the controller's package name but is signed with a different key.
        install(Protocol.CONTROLLER_PACKAGE, strangerCert, uid = 10_102)
        install("com.example.friend", friendCert, uid = 10_103)
    }

    private fun install(pkg: String, cert: ByteArray, uid: Int) {
        val info =
            PackageInfo().apply {
                packageName = pkg
                signatures = arrayOf(Signature(cert))
                applicationInfo = ApplicationInfo().apply { packageName = pkg; this.uid = uid }
            }
        shadowOf(context.packageManager).installPackage(info)
        shadowOf(context.packageManager).setPackagesForUid(uid, pkg)
    }

    private fun sha(cert: ByteArray) = SigningCerts.sha256Colon(cert)

    // ---- Fleet theme provider ----

    private fun provider(): FleetThemeProvider =
        Robolectric.setupContentProvider(FleetThemeProvider::class.java, FleetThemeContract.AUTHORITY)

    private fun queryAs(pkg: String?): Result<Int> {
        val p = provider()
        if (pkg != null) shadowOf(p).setCallingPackage(pkg)
        return runCatching { p.query(uriCurrent, null, null, null, null).use { it.count } }
    }

    private fun assertRefused(r: Result<Int>) {
        val e = r.exceptionOrNull()
        if (e !is SecurityException) fail("expected SecurityException, got ${e ?: "a cursor"}")
    }

    @Test
    fun themeRefusesCallerWithoutPackage() = assertRefused(queryAs(null))

    @Test
    fun themeRefusesUnknownPackage() = assertRefused(queryAs("com.example.stranger"))

    @Test
    fun themeRefusesUninstalledPackage() = assertRefused(queryAs("com.example.notinstalled"))

    @Test
    fun themeRefusesTrustedNameWithWrongCert() = assertRefused(queryAs(Protocol.CONTROLLER_PACKAGE))

    @Test
    fun themeServesPairedCaller() {
        settings.pairController("com.example.friend", sha(friendCert))
        assertEquals(1, queryAs("com.example.friend").getOrThrow())
        // The same name with another key is still refused.
        settings.pairController("com.example.friend", sha(strangerCert))
        assertRefused(queryAs("com.example.friend"))
    }

    @Test
    fun themeIsReadOnly() {
        settings.pairController("com.example.friend", sha(friendCert))
        val p = provider()
        shadowOf(p).setCallingPackage("com.example.friend")
        assertRefused(runCatching { p.insert(uriCurrent, ContentValues()); 0 })
        assertRefused(runCatching { p.update(uriCurrent, ContentValues(), null, null) })
        assertRefused(runCatching { p.delete(uriCurrent, null, null) })
    }

    // ---- Bridge Messenger ----

    private fun bridgeAs(uid: Int): JSONObject {
        val service = Robolectric.buildService(BridgeService::class.java).create().get()
        val messenger = Messenger(service.onBind(Intent(Protocol.PACKAGE_NAME + ".action.BRIDGE")))
        var reply: String? = null
        val replyTo = Messenger(Handler(Looper.getMainLooper()) { m -> reply = m.data.getString(Protocol.KEY_RESPONSE); true })
        val request =
            """
            {"op":"capabilities.get","requestId":"req-1","targetNodeRef":"${Protocol.PACKAGE_NAME}",
             "actionRef":"capabilities.get","params":{},"nonce":"${"a".repeat(32)}",
             "timestampMs":${System.currentTimeMillis()},"ttlMs":120000,"destructive":false}
            """.trimIndent()
        val msg =
            Message.obtain(null, Protocol.MSG_REQUEST).apply {
                data = Bundle().apply { putString(Protocol.KEY_REQUEST, request) }
                this.replyTo = replyTo
            }
        ShadowBinder.setCallingUid(uid)
        try {
            messenger.send(msg)
            shadowOf(Looper.getMainLooper()).idle()
        } finally {
            ShadowBinder.reset()
        }
        val text = reply
        if (text == null) fail("bridge sent no reply")
        return JSONObject(text!!)
    }

    private fun category(resp: JSONObject): String? = resp.optJSONObject("error")?.optString("category")

    @Test
    fun bridgeRefusesUnknownPackage() {
        val resp = bridgeAs(10_101)
        assertEquals(false, resp.getBoolean("ok"))
        assertEquals(ErrorCategory.NOT_PAIRED, category(resp))
    }

    @Test
    fun bridgeRefusesTrustedNameWithWrongCert() {
        val resp = bridgeAs(10_102)
        assertEquals(false, resp.getBoolean("ok"))
        assertEquals(ErrorCategory.NOT_PAIRED, category(resp))
    }

    @Test
    fun bridgeRefusesWhenPairedCertDiffers() {
        settings.pairController("com.example.friend", sha(strangerCert))
        assertEquals(ErrorCategory.NOT_PAIRED, category(bridgeAs(10_103)))
    }

    @Test
    fun bridgeGetsPastPairingForPairedCaller() {
        settings.pairController("com.example.friend", sha(friendCert))
        assertNotEquals(ErrorCategory.NOT_PAIRED, category(bridgeAs(10_103)))
    }
}
