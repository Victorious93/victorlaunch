package com.victorious.launch.launcher

import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import com.victorious.launch.core.launcher.IconPackContract
import org.xmlpull.v1.XmlPullParser

data class IconPackApp(
    val packageName: String,
    val label: String,
)

class IconPackManager(private val pm: PackageManager) {
    fun installedPacks(): List<IconPackApp> {
        val seen = LinkedHashMap<String, IconPackApp>()
        IconPackContract.THEME_ACTIONS.forEach { action ->
            val intent = Intent(action)
            pm.queryIntentActivities(intent, 0).forEach { info ->
                val pkg = info.activityInfo.packageName
                if (pkg !in seen) {
                    seen[pkg] = IconPackApp(pkg, info.loadLabel(pm).toString())
                }
            }
        }
        return seen.values.toList()
    }

    fun packIcon(packPackage: String): Drawable? =
        try {
            pm.getApplicationIcon(packPackage)
        } catch (_: Exception) {
            null
        }

    fun previewIcons(packPackage: String, limit: Int = 4): List<Drawable> {
        return try {
            val res = pm.getResourcesForApplication(packPackage)
            IconPackContract.previewDrawables(appFilter(packPackage), limit).mapNotNull { name ->
                val id = res.getIdentifier(name, "drawable", packPackage)
                if (id == 0) null else res.getDrawable(id, null)
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun loadComponentIcon(packPackage: String?, component: String): Drawable? {
        if (packPackage.isNullOrBlank()) return null
        val drawableName = appFilter(packPackage)[normalizeComponent(component)] ?: return null
        return try {
            val res = pm.getResourcesForApplication(packPackage)
            val id = res.getIdentifier(drawableName, "drawable", packPackage)
            if (id == 0) null else res.getDrawable(id, null)
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Reads the pack's appfilter.xml into the cache ahead of time. Large packs list thousands of
     * icons; without this the first home or drawer draw parsed it on the main thread.
     */
    fun prewarm(packPackage: String?) {
        if (!packPackage.isNullOrBlank()) appFilter(packPackage)
    }

    /** Every icon name a pack offers: its appfilter.xml targets plus drawable.xml, when present. */
    fun drawableNames(packPackage: String): List<String> {
        namesCache[packPackage]?.let { return it }
        val names = LinkedHashSet<String>(appFilter(packPackage).values)
        try {
            val res = pm.getResourcesForApplication(packPackage)
            val id = res.getIdentifier("drawable", "xml", packPackage)
            if (id != 0) {
                val parser = res.getXml(id)
                try {
                    var event = parser.eventType
                    while (event != XmlPullParser.END_DOCUMENT) {
                        if (event == XmlPullParser.START_TAG && parser.name == "item") {
                            parser.getAttributeValue(null, "drawable")?.takeIf { it.isNotBlank() }?.let { names += it }
                        }
                        event = parser.next()
                    }
                } finally {
                    parser.close()
                }
            }
        } catch (_: Exception) {
        }
        val list = names.toList()
        namesCache[packPackage] = list
        return list
    }

    /** One named drawable from [packPackage], or null when the pack or the name is gone. */
    fun loadDrawable(packPackage: String, name: String): Drawable? =
        try {
            val res = pm.getResourcesForApplication(packPackage)
            val id = res.getIdentifier(name, "drawable", packPackage)
            if (id == 0) null else res.getDrawable(id, null)
        } catch (_: Exception) {
            null
        }

    private fun appFilter(packPackage: String): Map<String, String> {
        cache[packPackage]?.let { return it }
        val parsed = parseAppFilter(packPackage)
        cache[packPackage] = parsed
        return parsed
    }

    private fun parseAppFilter(packPackage: String): Map<String, String> {
        return try {
            val res = pm.getResourcesForApplication(packPackage)
            val id = res.getIdentifier("appfilter", "xml", packPackage)
            if (id != 0) {
                val parser = res.getXml(id)
                try {
                    readItems(parser)
                } finally {
                    parser.close()
                }
            } else {
                res.assets.open("appfilter.xml").use { input ->
                    val pull = android.util.Xml.newPullParser()
                    pull.setInput(input, "UTF-8")
                    readItems(pull)
                }
            }
        } catch (_: Exception) {
            emptyMap()
        }
    }

    private fun readItems(parser: XmlPullParser): Map<String, String> {
        val out = HashMap<String, String>()
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG && parser.name == "item") {
                val component = parser.getAttributeValue(null, "component")
                val drawable = parser.getAttributeValue(null, "drawable")
                if (!component.isNullOrBlank() && !drawable.isNullOrBlank()) {
                    out[normalizeComponent(component)] = drawable
                }
            }
            event = parser.next()
        }
        return out
    }

    companion object {
        // Shared by home, the drawer, the theme gallery and the background prewarm.
        private val cache = java.util.concurrent.ConcurrentHashMap<String, Map<String, String>>()
        private val namesCache = java.util.concurrent.ConcurrentHashMap<String, List<String>>()

        fun normalizeComponent(raw: String): String {
            val trimmed = raw.trim()
            val inner =
                if (trimmed.startsWith("ComponentInfo{") && trimmed.endsWith("}")) {
                    trimmed.removePrefix("ComponentInfo{").removeSuffix("}")
                } else {
                    trimmed
                }
            return inner.lowercase()
        }
    }
}
