package com.victorious.launch

import android.content.Context
import android.content.Intent
import android.os.Process
import android.view.View
import android.view.ViewGroup
import com.victorious.launch.launcher.HomeActivity
import com.victorious.launch.launcher.InstalledAppsCache
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Pinned dock apps must be on screen as soon as Home is created again, before the background
 * catalog scan finishes. Home is created again when the activity is recreated or the launcher
 * process is restarted, which can happen while another app is in front and the user presses Home.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], shadows = [ShadowGitHubRefreshNoWorkManager::class, ShadowLauncherAppsGate::class])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DockHomeReturnTest {
    private val pkgs = listOf("com.example.phone", "com.example.messages", "com.example.camera", "com.example.maps")
    private val labels = setOf("phone", "messages", "camera", "maps")
    private val app: android.app.Application get() = RuntimeEnvironment.getApplication()

    private val controllers = mutableListOf<org.robolectric.android.controller.ActivityController<HomeActivity>>()

    private fun build(): org.robolectric.android.controller.ActivityController<HomeActivity> =
        Robolectric.buildActivity(HomeActivity::class.java).also { controllers += it }

    @org.junit.After
    fun tearDown() {
        ShadowLauncherAppsGate.gate?.countDown()
        ShadowLauncherAppsGate.gate = null
        controllers.forEach { c -> runCatching { c.pause().stop().destroy() } }
        controllers.clear()
    }

    @Before
    fun setup() {
        app.getSharedPreferences("launcher", 0).edit().clear().apply()
        app.getSharedPreferences("installed_apps_cache", 0).edit().clear().apply()
        InstalledAppsCache.forgetMemoryForTest()
        val sla = shadowOf(app.getSystemService(android.content.pm.LauncherApps::class.java))
        for (pkg in pkgs) {
            val ai = android.content.pm.ActivityInfo().apply {
                packageName = pkg
                name = "$pkg.Main"
                applicationInfo = android.content.pm.ApplicationInfo().apply {
                    packageName = pkg
                    flags = android.content.pm.ApplicationInfo.FLAG_INSTALLED
                }
                exported = true
                enabled = true
                nonLocalizedLabel = pkg.substringAfterLast('.')
            }
            val internal =
                Class.forName("android.content.pm.LauncherActivityInfoInternal")
                    .getConstructor(
                        android.content.pm.ActivityInfo::class.java,
                        Class.forName("android.content.pm.IncrementalStatesInfo"),
                        android.os.UserHandle::class.java,
                    )
                    .newInstance(ai, Class.forName("android.content.pm.IncrementalStatesInfo").getConstructor().newInstance(), Process.myUserHandle())
            val lai =
                android.content.pm.LauncherActivityInfo::class.java
                    .getDeclaredConstructor(Context::class.java, Class.forName("android.content.pm.LauncherActivityInfoInternal"))
                    .apply { isAccessible = true }
                    .newInstance(app, internal)
            sla.addActivity(Process.myUserHandle(), lai)
        }
        app.getSharedPreferences("launcher", 0).edit()
            .putString("dock", org.json.JSONArray(pkgs).toString())
            .apply()
    }

    private fun dockLabels(a: HomeActivity): Set<String> {
        val la = app.getSystemService(android.content.pm.LauncherApps::class.java)
        val out = mutableListOf<String>()
        texts(a.window.decorView, out)
        return out.map { it.trim('[', ']') }.filter { it in labels }.toSet()
    }

    private fun texts(v: View, out: MutableList<String>) {
        val m = v.javaClass.methods.firstOrNull { it.name == "getSemanticsOwner" }
        if (m != null) {
            val owner = m.invoke(v)!!
            val root = owner.javaClass.methods.first { it.name == "getUnmergedRootSemanticsNode" }.invoke(owner) as androidx.compose.ui.semantics.SemanticsNode
            fun walk(n: androidx.compose.ui.semantics.SemanticsNode) {
                n.config.forEach { (k, value) ->
                    if (k.name == "Text") {
                        (value as? List<*>)?.forEach { t -> out += t.toString() }
                    }
                }
                n.children.forEach { walk(it) }
            }
            walk(root)
        }
        if (v is ViewGroup) for (i in 0 until v.childCount) texts(v.getChildAt(i), out)
    }

    private fun settle() {
        shadowOf(android.os.Looper.getMainLooper()).idle()
        Thread.sleep(300)
        shadowOf(android.os.Looper.getMainLooper()).idle()
    }

    // Robolectric stops running Compose effects in later Home launches within one JVM sandbox
    // once an earlier test method has finished, so all three checks share one launch sequence.
    @Test
    fun dockAppsAreReadyWhenHomeComesBack() {
        cacheSurvivesANewProcess()
        dockStaysWhileReturningFromAnotherApp()
        dockIsShownBeforeTheCatalogScanWhenHomeIsCreatedAgain()
    }

    private fun cacheSurvivesANewProcess() {
        val c = build().setup()
        settle()
        assertEquals(labels, dockLabels(c.get()))
        InstalledAppsCache.forgetMemoryForTest()
        val restored = InstalledAppsCache.load(app)
        assertEquals(pkgs.toSet(), restored.map { it.packageName }.toSet())
    }

    private fun dockIsShownBeforeTheCatalogScanWhenHomeIsCreatedAgain() {
        val first = build().setup()
        settle()
        assertEquals("dock should load on the first visit", labels, dockLabels(first.get()))
        first.pause().stop().destroy()

        // A new process: nothing in memory, only what was saved.
        InstalledAppsCache.forgetMemoryForTest()

        // The installed apps can't be listed any more (scan returns nothing), so any dock app
        // shown on the first started frame can only have come from the saved list.
        org.robolectric.shadows.ShadowLauncherApps::class.java.getDeclaredMethod("reset").apply { isAccessible = true }.invoke(null)
        val gate = java.util.concurrent.CountDownLatch(1)
        ShadowLauncherAppsGate.gate = gate
        val again = build().setup()
        shadowOf(android.os.Looper.getMainLooper()).idle()
        val beforeScan = dockLabels(again.get())
        gate.countDown()
        ShadowLauncherAppsGate.gate = null
        assertEquals("pinned dock apps should be on the first frame of a recreated Home", labels, beforeScan)
    }

    private fun dockStaysWhileReturningFromAnotherApp() {
        val c = build().setup()
        settle()
        assertEquals(labels, dockLabels(c.get()))
        c.pause().stop()
        c.newIntent(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_BROUGHT_TO_FRONT))
        c.restart().start().resume()
        assertEquals("returning to Home must not clear the dock", labels, dockLabels(c.get()))
    }
}
