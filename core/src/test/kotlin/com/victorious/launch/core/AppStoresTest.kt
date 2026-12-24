package com.victorious.launch.core

import com.victorious.launch.core.launcher.AppStore
import com.victorious.launch.core.launcher.AppStores
import com.victorious.launch.core.launcher.HomeLayoutConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppStoresTest {
    private val play = AppStore("com.android.vending", "Google Play Store")
    private val fdroid = AppStore("org.fdroid.fdroid", "F-Droid")

    @Test
    fun knownStoresJoinWhatAndroidFoundWithoutDuplicates() {
        val merged = AppStores.merge(listOf(play), setOf("com.android.vending", "org.fdroid.fdroid", "com.other"), "com.victorious.launch")
        assertEquals(listOf("F-Droid", "Google Play Store"), merged.map { it.label })
    }

    @Test
    fun oneStoreOpensManyAskAndTheRememberedOneWins() {
        assertEquals(AppStores.Choice.None, AppStores.choose(emptyList(), null))
        assertEquals(AppStores.Choice.Open(play), AppStores.choose(listOf(play), null))
        assertTrue(AppStores.choose(listOf(fdroid, play), null) is AppStores.Choice.Ask)
        assertEquals(AppStores.Choice.Open(fdroid), AppStores.choose(listOf(fdroid, play), "org.fdroid.fdroid"))
        // A remembered store that was uninstalled falls back to asking.
        assertTrue(AppStores.choose(listOf(fdroid, play), "com.aurora.store") is AppStores.Choice.Ask)
    }

    @Test
    fun searchBarIsOnByDefaultAndSurvivesEncoding() {
        assertTrue(HomeLayoutConfig().homeSearchBar)
        val off = HomeLayoutConfig().copy(homeSearchBar = false)
        assertFalse(HomeLayoutConfig.decode(off.encode()).homeSearchBar)
    }
}
