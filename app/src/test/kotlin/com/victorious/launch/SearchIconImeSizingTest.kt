package com.victorious.launch

import android.app.Activity
import android.os.Bundle
import android.os.Process
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import com.victorious.launch.island.IslandManager
import com.victorious.launch.launcher.AllAppsDrawer
import com.victorious.launch.launcher.AppCatalog
import com.victorious.launch.launcher.IconPackManager
import com.victorious.launch.launcher.LaunchableApp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

class SearchIconImeActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
    }
}

/**
 * Search results (the drawer opened from the home search bar, which focuses the field and opens the
 * keyboard) must keep square app icons of the same size whether the keyboard is up or down, and must
 * show each app's name under its icon.
 *
 * Opening search focuses the field, so the keyboard is up while the query is still empty. That used to
 * be remembered as the cell height, and once the user typed, every result cell dropped to 56dp:
 * icons were squashed vertically and the names under them were clipped away.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], shadows = [ShadowGitHubRefreshNoWorkManager::class], qualifiers = "w411dp-h891dp-420dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SearchIconImeSizingTest {
    private val tall = 891
    private val keyboardUp = 520

    private class Tile(val icon: Rect, val label: Rect?) { override fun toString() = "icon=$icon label=$label" }

    @Test
    fun searchIconsStaySquareAndNamedWhileTheKeyboardIsUp() {
        val c = Robolectric.buildActivity(SearchIconImeActivity::class.java).setup()
        val a = c.get()
        val apps = (1..12).map { i ->
            LaunchableApp("com.example.app$i", "Sample$i", "com.example.app$i/.Main", Process.myUserHandle(), 0L, false)
        }
        val viewport = mutableStateOf(tall)
        a.setContent {
            Box(Modifier.width(411.dp).height(viewport.value.dp)) {
                AllAppsDrawer(
                    apps = apps,
                    islandApps = emptyList(),
                    tab = 0,
                    islandLocked = false,
                    searchFocused = true,
                    catalog = AppCatalog(a),
                    iconPack = IconPackManager(a.packageManager),
                    iconPackPackage = null,
                    onTab = {},
                    onLaunch = {},
                    onPinWorkspace = {},
                    onPinDock = {},
                    onCreateFolder = {},
                    onClose = {},
                    island = IslandManager(a),
                    activity = a,
                    onOpenIsland = {},
                )
            }
        }

        // Drawer opened for search, keyboard still down, nothing typed yet: the reference size.
        settle()
        val reference = tile(a, "com.example.app1/.Main")
        assertSquare(reference, "drawer icon before searching")
        assertLabelUnderIcon(reference, "drawer before searching")

        // The keyboard comes up before the first letter (search opens focused).
        viewport.value = keyboardUp
        settle()
        setQuery(a, "Sample")
        settle()
        val typedKeyboardUp = tile(a, "com.example.app1/.Main")
        assertSquare(typedKeyboardUp, "search result icon with the keyboard up")
        assertSameSize(reference.icon, typedKeyboardUp.icon, "search result icon with the keyboard up")
        assertLabelUnderIcon(typedKeyboardUp, "search result with the keyboard up")
        for (i in 2..4) {
            val other = tile(a, "com.example.app$i/.Main")
            assertSameSize(reference.icon, other.icon, "search result icon $i with the keyboard up")
            assertLabelUnderIcon(other, "search result $i with the keyboard up")
        }

        // Keyboard goes away while the query is still there.
        viewport.value = tall
        settle()
        val typedKeyboardDown = tile(a, "com.example.app1/.Main")
        assertSquare(typedKeyboardDown, "search result icon with the keyboard down")
        assertSameSize(reference.icon, typedKeyboardDown.icon, "search result icon with the keyboard down")
        assertLabelUnderIcon(typedKeyboardDown, "search result with the keyboard down")
        c.pause().stop().destroy()
    }

    private fun settle() {
        draw()
        repeat(6) {
            shadowOf(android.os.Looper.getMainLooper()).idle()
            Thread.sleep(200)
        }
    }

    private fun draw() {
        // Draw every window so Compose applies pending layout and semantics before we read bounds.
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        val roots = android.view.inspector.WindowInspector.getGlobalWindowViews()
        for (root in roots) {
            if (root.width <= 0 || root.height <= 0) continue
            val bmp = android.graphics.Bitmap.createBitmap(root.width, root.height, android.graphics.Bitmap.Config.ARGB_8888)
            root.draw(android.graphics.Canvas(bmp))
        }
    }

    private fun assertSquare(t: Tile, what: String) {
        val w = t.icon.width
        val h = t.icon.height
        assertTrue("$what should be drawn, bounds=" + t.icon, w > 0f && h > 0f)
        assertTrue("$what should be square, was " + w + "x" + h + " px", kotlin.math.abs(w - h) <= 1f)
    }

    private fun assertSameSize(expected: Rect, actual: Rect, what: String) {
        assertEquals("$what width", expected.width, actual.width, 1f)
        assertEquals("$what height", expected.height, actual.height, 1f)
    }

    private fun assertLabelUnderIcon(t: Tile, what: String) {
        val label = t.label
        assertTrue("$what should show the app name under the icon", label != null && label.width > 0f && label.height > 0f)
        assertTrue("$what app name should sit below the icon", label!!.top >= t.icon.bottom - 1f)
    }

    private fun tile(a: Activity, component: String): Tile {
        val nodes = mutableListOf<SemanticsNode>()
        fun walk(n: SemanticsNode) {
            nodes += n
            n.children.forEach { walk(it) }
        }
        roots(a).forEach { walk(it) }
        val icon = nodes.firstOrNull { it.config.getOrNull(SemanticsProperties.TestTag) == "app-icon:$component" }
            ?: error("icon for $component not composed")
        val labelText = "Sample" + component.substringAfter("app").substringBefore("/")
        var label: Rect? = null
        fun findLabel(n: SemanticsNode) {
            val texts = n.config.getOrNull(SemanticsProperties.Text)?.map { it.text }.orEmpty()
            if (labelText in texts) label = n.boundsInRoot
            n.children.forEach { findLabel(it) }
        }
        roots(a).forEach { findLabel(it) }
        return Tile(icon.boundsInRoot, label)
    }

    private fun setQuery(a: Activity, q: String) {
        val nodes = mutableListOf<SemanticsNode>()
        fun walk(n: SemanticsNode) {
            nodes += n
            n.children.forEach { walk(it) }
        }
        roots(a).forEach { walk(it) }
        val node = nodes.first { it.config.any { e -> e.key.name == "SetText" } }
        val entry = node.config.first { it.key.name == "SetText" }
        val action = (entry.value as Any).javaClass.methods.first { it.name == "getAction" }.invoke(entry.value)!!
        val m = action.javaClass.methods.first { it.parameterCount == 1 }.apply { isAccessible = true }
        check(m.invoke(action, androidx.compose.ui.text.AnnotatedString(q)) == true) { "could not type the query" }
    }

    private fun roots(a: Activity): List<SemanticsNode> {
        val out = mutableListOf<SemanticsNode>()
        fun walk(v: android.view.View) {
            val m = v.javaClass.methods.firstOrNull { it.name == "getSemanticsOwner" }
            if (m != null) {
                val owner = m.invoke(v)!!
                out += owner.javaClass.methods.first { it.name == "getUnmergedRootSemanticsNode" }.invoke(owner) as SemanticsNode
            }
            if (v is android.view.ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(a.window.decorView)
        return out
    }
}
