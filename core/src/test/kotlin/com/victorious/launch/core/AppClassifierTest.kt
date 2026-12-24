package com.victorious.launch.core

import com.victorious.launch.core.launcher.AppCategory
import com.victorious.launch.core.launcher.AppClassifier
import com.victorious.launch.core.launcher.DrawerModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppClassifierTest {
    private val productivity = 7
    private val maps = 6
    private val game = 0

    private fun cat(pkg: String, label: String, android: Int? = null, system: Boolean = false) =
        AppClassifier.categorize(pkg, label, android, system)

    @Test
    fun fleetIsByExactPackageNotPrefix() {
        assertEquals(AppCategory.FLEET, cat("com.victorious.sms", "VictorSMS"))
        assertEquals(AppCategory.FLEET, cat("com.victorious.launch", "VictorLaunch"))
        // The user's standalone apps share the prefix but are not fleet apps.
        assertEquals(AppCategory.READING, cat("com.victorious.akbaracademy", "Akbar Academy", productivity))
        assertTrue(AppCategory.FLEET != cat("com.victorious.match", "MatchVictorious"))
        assertTrue(AppCategory.FLEET != cat("com.victorious.victoryped", "VictoryPed"))
        assertFalse("com.victorious.match" in AppClassifier.FLEET_PACKAGES)
        assertFalse("com.termux" in AppClassifier.FLEET_PACKAGES)
    }

    @Test
    fun feedAddsFleetAppsButNeverStandaloneOnes() {
        val fleet = AppClassifier.fleetPackages(listOf("com.victorious.newtool", "com.victorious.match"))
        assertTrue("com.victorious.newtool" in fleet)
        assertFalse("com.victorious.match" in fleet)
        assertEquals(AppCategory.FLEET, AppClassifier.categorize("com.victorious.newtool", "New Tool", fleetPackages = fleet))
    }

    @Test
    fun aiAppsAreNotWorkEvenWhenTheyDeclareProductivity() {
        assertEquals(AppCategory.AI, cat("com.openai.chatgpt", "ChatGPT", productivity))
        assertEquals(AppCategory.AI, cat("com.anthropic.claude", "Claude", productivity))
        assertEquals(AppCategory.AI, cat("com.example.duet", "Claude Duet", productivity))
        assertEquals(AppCategory.AI, cat("com.example.grokbot", "Grok Bot", productivity))
    }

    @Test
    fun screenshotMisfilesGoWhereTheyBelong() {
        assertEquals(AppCategory.TOOLS, cat("com.google.android.deskclock", "Clock", productivity))
        assertEquals(AppCategory.PRODUCTIVITY, cat("com.google.android.calendar", "Calendar", productivity))
        assertEquals(AppCategory.GAMES, cat("com.google.android.play.games", "Games", productivity))
        assertEquals(AppCategory.READING, cat("com.example.k8s", "Kubernetes eBook", maps))
        assertEquals(AppCategory.SMART_HOME, cat("com.google.android.apps.chromecast.app", "Home"))
        assertEquals(AppCategory.DEV, cat("moe.shizuku.privileged.api", "Shizuku+"))
        assertEquals(AppCategory.DEV, cat("com.twofasapp", "2FAS Auth", productivity))
        assertEquals(AppCategory.DEV, cat("com.github.android", "GitHub", productivity))
        assertEquals(AppCategory.DEV, cat("com.example.api", "ApiClient", productivity))
        assertEquals(AppCategory.DEV, cat("com.example.agent", "CodeAgent", productivity))
        assertEquals(AppCategory.GAMES, cat("com.example.soh", "Ship of Harkinian"))
        assertEquals(AppCategory.TOOLS, cat("com.example.hermit", "Hermit", productivity))
    }

    @Test
    fun wordsMatchAtWordStartsAndPackageSegments() {
        // "Notebook" has no "books"; "barcode" is not "code".
        assertEquals(AppCategory.PRODUCTIVITY, cat("com.example.notebook", "Notebook notes"))
        assertEquals(AppCategory.TOOLS, cat("com.example.barcode", "Barcode QR"))
        assertEquals(AppCategory.SOCIAL, cat("org.telegram.messenger", "Telegram"))
        assertEquals(AppCategory.SOCIAL, cat("com.example.messenger", "Talk"))
    }

    @Test
    fun manifestCategoryThenSystemFlagAreLastResorts() {
        assertEquals(AppCategory.GAMES, cat("com.foo.bar", "Zorbo", game))
        assertEquals(AppCategory.MAPS, cat("com.foo.bar", "Zorbo", maps))
        assertEquals(AppCategory.SYSTEM, cat("com.vendor.thing", "Thing", system = true))
        assertEquals(AppCategory.OTHER, cat("com.vendor.thing", "Thing", -1))
    }

    @Test
    fun overridesRoundTripAndDropUnknownNames() {
        val one = DrawerModel.withOverride(emptyMap(), "com.example.k8s", AppCategory.READING)
        val raw = DrawerModel.encodeOverrides(one)
        assertEquals(one, DrawerModel.decodeOverrides(raw))
        assertEquals(emptyMap<String, AppCategory>(), DrawerModel.withOverride(one, "com.example.k8s", null))
        assertEquals(
            mapOf("a" to AppCategory.GAMES),
            DrawerModel.decodeOverrides("""{"a":"GAMES","b":"NOT_A_CATEGORY"}"""),
        )
        assertEquals(emptyMap<String, AppCategory>(), DrawerModel.decodeOverrides("not json"))
    }

    @Test
    fun arcadeHoldsTheUsersGamesButNotBoz() {
        listOf(
            "org.dolphinemu.dolphinemu" to "Dolphin",
            "org.vita3k.emulator" to "Vita3K",
            "com.linkzenic.soh" to "Ship of Harkinian",
            "org.victoriousframework.victorlink64" to "VictorLink64",
            "com.victorious.zombie" to "Victor Zombies",
        ).forEach { (pkg, label) -> assertEquals(pkg, AppCategory.ARCADE, cat(pkg, label, game)) }
        // The user asked to keep BOZ out of the Arcade folder.
        assertTrue(AppCategory.ARCADE != cat("com.teamvictorious.boz108.diag", "BOZ Diagnostic", game))
        // Arcade wins even if a feed ever lists one of these as a fleet app.
        assertEquals(AppCategory.ARCADE, AppClassifier.categorize("com.victorious.zombie", fleetPackages = setOf("com.victorious.zombie")))
        // Other games stay in Games.
        assertEquals(AppCategory.GAMES, cat("org.ppsspp.ppsspp", "PPSSPP"))
    }

    @Test
    fun appStoresGetTheirOwnCategory() {
        assertEquals(AppCategory.APP_STORES, cat("org.fdroid.fdroid", "F-Droid"))
        assertEquals(AppCategory.APP_STORES, cat("com.looker.droidify", "Droid-ify"))
        assertEquals(AppCategory.APP_STORES, cat("com.aurora.store", "Aurora Store"))
        assertEquals(AppCategory.APP_STORES, cat("dev.imranr.obtainium", "Obtainium"))
        assertEquals(AppCategory.APP_STORES, cat("com.android.vending", "Google Play Store", system = true))
        assertEquals(AppCategory.APP_STORES, cat("app.accrescent.client", "Accrescent"))
        // An unknown store found by Android's app-market screen.
        assertEquals(
            AppCategory.APP_STORES,
            AppClassifier.categorize("com.example.repo", "Repo Hub", fleetPackages = emptySet(), marketPackages = setOf("com.example.repo")),
        )
        // A store word in the label.
        assertEquals(AppCategory.APP_STORES, cat("com.example.x", "Neo Store"))
        // An app's own F-Droid build is not a store.
        assertTrue(AppCategory.APP_STORES != cat("org.example.notes.fdroid", "Notes"))
        // Shopping apps stay in Shopping.
        assertEquals(AppCategory.SHOPPING, cat("com.walmart.android", "Walmart"))
    }
}
