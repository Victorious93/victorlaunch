package com.victorious.launch.core

import com.victorious.launch.core.launcher.AppStore
import com.victorious.launch.core.launcher.AppStores
import org.junit.Assert.assertEquals
import org.junit.Test

class VictoriousStoreDiscoveryTest {
    private val launcher = "com.victorious.launch"
    private val release = AppStore("com.victorious.store", "Victorious Store")
    private val debug = AppStore("com.victorious.store.debug", "Victorious Store (debug)")
    private val play = AppStore("com.android.vending", "Google Play Store")

    @Test
    fun installedReleaseAndDebugAppearEvenWithoutMarketIntent() {
        assertEquals(listOf(release), AppStores.merge(emptyList(), setOf(release.packageName), launcher))
        assertEquals(listOf(debug), AppStores.merge(emptyList(), setOf(debug.packageName), launcher))
        assertEquals(
            listOf(release, debug),
            AppStores.merge(emptyList(), setOf(release.packageName, debug.packageName), launcher),
        )
    }

    @Test
    fun existingDefaultIsPreservedAndStoreCanBeSelected() {
        val stores = AppStores.merge(listOf(play), setOf(play.packageName, debug.packageName), launcher)
        assertEquals(AppStores.Choice.Open(play), AppStores.choose(stores, play.packageName))
        assertEquals(AppStores.Choice.Open(debug), AppStores.choose(stores, debug.packageName))
    }

    @Test
    fun missingStoreDoesNotAppearAndDiscoveryDoesNotDuplicateIt() {
        assertEquals(emptyList<AppStore>(), AppStores.merge(emptyList(), emptySet(), launcher))
        assertEquals(
            listOf(release),
            AppStores.merge(listOf(release), setOf(release.packageName), launcher),
        )
        assertEquals(AppStores.Choice.Open(play), AppStores.choose(listOf(play), debug.packageName))
    }
}
