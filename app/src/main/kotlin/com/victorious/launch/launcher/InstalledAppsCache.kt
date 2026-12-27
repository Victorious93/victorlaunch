package com.victorious.launch.launcher

import android.content.Context
import android.os.UserManager
import com.victorious.launch.core.launcher.AppCategory
import org.json.JSONArray
import org.json.JSONObject

/**
 * The last installed-app list Home showed, kept in memory and on disk.
 *
 * Since VictorSpaces (#224) Home starts with an empty app list and fills it from a background
 * catalog scan, so the first frame never waits on PackageManager. Dock and workspace pins are
 * resolved against that list, so every time Home's composition is created again (the activity is
 * recreated, or the launcher process is started again after Android reclaimed it while another app
 * was in front) the dock stayed empty until the scan finished. Seeding from this cache puts the
 * pinned apps back on the first frame; the background scan then corrects anything that changed.
 */
object InstalledAppsCache {
    private const val PREFS = "installed_apps_cache"
    private const val KEY = "apps_v1"

    @Volatile
    private var memory: List<LaunchableApp>? = null

    /** Last known apps (both profiles), or an empty list when nothing was saved yet. */
    fun load(context: Context): List<LaunchableApp> {
        memory?.let { return it }
        val loaded = readDisk(context)
        memory = loaded
        return loaded
    }

    /** Remembers [apps] (both profiles) for the next time Home is created. */
    fun save(context: Context, apps: List<LaunchableApp>) {
        if (memory == apps) return
        memory = apps
        runCatching {
            val arr = JSONArray()
            apps.forEach { app ->
                arr.put(
                    JSONObject()
                        .put("p", app.packageName)
                        .put("l", app.label)
                        .put("c", app.component)
                        .put("s", app.userSerial)
                        .put("w", app.isWorkProfile)
                        .put("k", app.category.name)
                        .put("m", app.fleetMember)
                        .put("f", app.firstInstallMs),
                )
            }
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, arr.toString()).apply()
        }
    }

    private fun readDisk(context: Context): List<LaunchableApp> =
        runCatching {
            val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null) ?: return emptyList()
            val users = context.getSystemService(UserManager::class.java)
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.getJSONObject(i)
                val serial = o.getLong("s")
                val user = users.getUserForSerialNumber(serial) ?: return@mapNotNull null
                LaunchableApp(
                    packageName = o.getString("p"),
                    label = o.getString("l"),
                    component = o.getString("c"),
                    user = user,
                    userSerial = serial,
                    isWorkProfile = o.getBoolean("w"),
                    category = runCatching { AppCategory.valueOf(o.getString("k")) }.getOrDefault(AppCategory.OTHER),
                    // Saved before the fleet flag existed: a cached Fleet category meant a fleet app.
                    fleetMember = o.optBoolean("m", false) || o.optString("k") == AppCategory.FLEET.name,
                    firstInstallMs = o.optLong("f", 0L),
                )
            }
        }.getOrDefault(emptyList())

    /** Drops the in-memory copy, as a new process would. */
    internal fun forgetMemoryForTest() {
        memory = null
    }
}
