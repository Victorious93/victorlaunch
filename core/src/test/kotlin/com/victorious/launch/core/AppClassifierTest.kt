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
        // Fleet apps keep their normal category and are fleet members on top of it.
        assertEquals(AppCategory.MESSAGING, cat("com.victorious.sms", "VictorSMS"))
        assertTrue(AppClassifier.isFleetApp("com.victorious.sms"))
        assertTrue(AppClassifier.isFleetApp("com.victorious.launch"))
        // The user's standalone apps share the prefix but are not fleet apps.
        assertEquals(AppCategory.READING, cat("com.victorious.akbaracademy", "Akbar Academy", productivity))
        assertFalse(AppClassifier.isFleetApp("com.victorious.match"))
        assertFalse(AppClassifier.isFleetApp("com.victorious.victoryped"))
        assertFalse("com.victorious.match" in AppClassifier.FLEET_PACKAGES)
        assertFalse("com.termux" in AppClassifier.FLEET_PACKAGES)
    }

    @Test
    fun feedAddsFleetAppsButNeverStandaloneOnes() {
        val fleet = AppClassifier.fleetPackages(listOf("com.victorious.newtool", "com.victorious.match"))
        assertTrue("com.victorious.newtool" in fleet)
        assertFalse("com.victorious.match" in fleet)
        assertTrue(AppClassifier.isFleetApp("com.victorious.newtool", fleet))
        assertFalse(AppClassifier.isFleetApp("com.victorious.match", fleet))
        assertEquals(AppCategory.OTHER, AppClassifier.categorize("com.victorious.newtool", "New Tool", fleetPackages = fleet))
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
        // Whole words only: "CodeAgent" no longer matches a "code" prefix; it follows what it declares.
        assertEquals(AppCategory.PRODUCTIVITY, cat("com.example.agent", "CodeAgent", productivity))
        assertEquals(AppCategory.GAMES, cat("com.example.soh", "Ship of Harkinian"))
        assertEquals(AppCategory.TOOLS, cat("com.example.hermit", "Hermit", productivity))
    }

    @Test
    fun wordsMatchWholeWordsOnly() {
        // "Notebook" has no "books"; "barcode" is not "code".
        assertEquals(AppCategory.PRODUCTIVITY, cat("com.example.notebook", "Notebook notes"))
        assertEquals(AppCategory.TOOLS, cat("com.example.barcode", "Barcode QR"))
        assertEquals(AppCategory.MESSAGING, cat("org.telegram.messenger", "Telegram"))
        assertEquals(AppCategory.MESSAGING, cat("com.example.messenger", "Talk"))
        // Plurals still match.
        assertEquals(AppCategory.BROWSERS, cat("com.example.x", "Fast Browsers"))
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
        assertEquals(AppCategory.APP_STORES, cat("com.victorious.store", "Victorious Store"))
        assertEquals(AppCategory.APP_STORES, cat("com.victorious.store.debug", "Victorious Store (debug)"))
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

    private fun role(pkg: String, label: String, roles: com.victorious.launch.core.launcher.RoleHints, android: Int? = null) =
        AppClassifier.categorize(pkg, label, android, roles = roles)

    @Test
    fun browsersHaveTheirOwnCategory() {
        listOf(
            "com.android.chrome" to "Chrome",
            "org.mozilla.firefox" to "Firefox",
            "com.brave.browser" to "Brave",
            "com.microsoft.emmx" to "Edge",
            "com.duckduckgo.mobile.android" to "DuckDuckGo",
            "com.opera.browser" to "Opera",
            "com.opera.mini.native" to "Opera Mini",
            "com.sec.android.app.sbrowser" to "Internet",
            "com.vivaldi.browser" to "Vivaldi",
            "org.mozilla.focus" to "Firefox Focus",
        ).forEach { (pkg, label) -> assertEquals(pkg, AppCategory.BROWSERS, cat(pkg, label, system = true)) }
        // An unknown browser found by Android (CATEGORY_APP_BROWSER or a generic https:// handler).
        assertEquals(
            AppCategory.BROWSERS,
            role("com.example.webb", "Webb", com.victorious.launch.core.launcher.RoleHints(browsers = setOf("com.example.webb"))),
        )
        // A browser word in the name.
        assertEquals(AppCategory.BROWSERS, cat("com.example.x", "Night Browser"))
        // Victorious Browser is a fleet app and a browser.
        assertEquals(AppCategory.BROWSERS, cat("com.victorious.browser", "Victorious Browser"))
        assertTrue(AppClassifier.isFleetApp("com.victorious.browser"))
    }

    @Test
    fun messagingPhoneAndContactsShareMessaging() {
        listOf(
            "com.whatsapp" to "WhatsApp",
            "org.telegram.messenger" to "Telegram",
            "org.thoughtcrime.securesms" to "Signal",
            "com.facebook.orca" to "Messenger",
            "com.google.android.apps.messaging" to "Messages",
            "com.samsung.android.messaging" to "Messages",
            "com.google.android.dialer" to "Phone",
            "com.google.android.contacts" to "Contacts",
            "com.victorious.sms" to "VictorSMS",
        ).forEach { (pkg, label) -> assertEquals(pkg, AppCategory.MESSAGING, cat(pkg, label)) }
        assertTrue(AppClassifier.isFleetApp("com.victorious.sms"))
        // The dialer and contacts found by Android's intents.
        assertEquals(
            AppCategory.MESSAGING,
            role("com.vendor.dialer", "Call", com.victorious.launch.core.launcher.RoleHints(messaging = setOf("com.vendor.dialer"))),
        )
        // Social networks stay in Social.
        assertEquals(AppCategory.SOCIAL, cat("com.instagram.android", "Instagram"))
        assertEquals(AppCategory.SOCIAL, cat("com.reddit.frontpage", "Reddit"))
    }

    @Test
    fun photosCameraAndFilesSplitOut() {
        assertEquals(AppCategory.PHOTOS, cat("com.google.android.apps.photos", "Photos"))
        assertEquals(AppCategory.PHOTOS, cat("com.google.android.GoogleCamera", "Camera"))
        assertEquals(AppCategory.PHOTOS, cat("com.example.cam", "Open Camera"))
        assertEquals(AppCategory.PHOTOS, role("com.vendor.gallery", "Pics", com.victorious.launch.core.launcher.RoleHints(photos = setOf("com.vendor.gallery"))))
        // Android's image category goes to Photos & Camera; audio and video stay in Media.
        assertEquals(AppCategory.PHOTOS, cat("com.example.img", "Zorbo", 3))
        assertEquals(AppCategory.MEDIA, cat("com.example.aud", "Zorbo", 1))
        assertEquals(AppCategory.MEDIA, cat("com.spotify.music", "Spotify"))
        listOf(
            "com.google.android.apps.nbu.files" to "Files",
            "pl.solidexplorer2" to "Solid Explorer",
            "com.mixplorer" to "MiXplorer",
            "com.estrongs.android.pop" to "ES File Explorer",
            "com.sec.android.app.myfiles" to "My Files",
            "ai.victorious.filemanager" to "VictorFiles",
        ).forEach { (pkg, label) -> assertEquals(pkg, AppCategory.FILES, cat(pkg, label)) }
        assertTrue(AppClassifier.isFleetApp("ai.victorious.filemanager"))
        assertEquals(AppCategory.FILES, cat("com.example.fx", "File Manager Plus"))
    }

    @Test
    fun walletIsMoneyAndUberEatsIsShopping() {
        assertEquals(AppCategory.FINANCE, cat("com.google.android.apps.walletnfcrel", "Wallet"))
        assertEquals(AppCategory.SHOPPING, cat("com.ubercab.eats", "Uber Eats"))
        assertEquals(AppCategory.SHOPPING, cat("com.example.eats", "Uber Eats"))
        assertEquals(AppCategory.MAPS, cat("com.ubercab", "Uber"))
    }

    @Test
    fun prefixFalsePositivesAreGone() {
        assertTrue(AppCategory.DEV != cat("com.example.codec", "Codec"))
        assertTrue(AppCategory.PRODUCTIVITY != cat("com.example.driver", "Driver"))
        assertTrue(AppCategory.MAPS != cat("com.example.tripod", "Tripod"))
        assertTrue(AppCategory.SOCIAL != cat("com.example.sig", "Signal Strength"))
        assertTrue(AppCategory.MESSAGING != cat("com.example.sig", "Signal Strength"))
        assertTrue(AppCategory.DEV != cat("com.example.pv", "Photo Vault"))
        assertEquals(AppCategory.PHOTOS, cat("com.example.pv", "Photo Vault"))
        assertTrue(AppCategory.DEV != cat("com.example.mx", "Matrix Calculator"))
        assertTrue(AppCategory.PRODUCTIVITY != cat("com.example.rt", "Radio Tuner"))
    }

    @Test
    fun androidCategoryBeatsKeywords() {
        // Declares games, even though the name says music.
        assertEquals(AppCategory.GAMES, cat("com.example.mm", "Music Quiz", game))
        // A role from Android beats the known-package table.
        assertEquals(
            AppCategory.BROWSERS,
            role("com.google.android.apps.nbu.files", "Files", com.victorious.launch.core.launcher.RoleHints(browsers = setOf("com.google.android.apps.nbu.files"))),
        )
        // Email role goes to Work.
        assertEquals(
            AppCategory.PRODUCTIVITY,
            role("com.example.mail", "Post", com.victorious.launch.core.launcher.RoleHints(email = setOf("com.example.mail"))),
        )
    }

    @Test
    fun fleetAppsShowUnderFleetAndTheirOwnChip() {
        val chips = DrawerModel.chipsFor(cat("com.victorious.browser", "Victorious Browser"), AppClassifier.isFleetApp("com.victorious.browser"))
        assertEquals(setOf(AppCategory.FLEET, AppCategory.BROWSERS), chips)
        val sms = DrawerModel.chipsFor(cat("com.victorious.sms", "VictorSMS"), AppClassifier.isFleetApp("com.victorious.sms"))
        assertEquals(setOf(AppCategory.FLEET, AppCategory.MESSAGING), sms)
        assertEquals(setOf(AppCategory.BROWSERS), DrawerModel.chipsFor(AppCategory.BROWSERS, false))
        assertEquals(
            listOf(AppCategory.FLEET, AppCategory.BROWSERS, AppCategory.MESSAGING),
            DrawerModel.presentChips(listOf(AppCategory.MESSAGING to true, AppCategory.BROWSERS to false)),
        )
    }

    @Test
    fun chipOrderIsTheApprovedLineup() {
        assertEquals(
            listOf(
                "Fleet", "Arcade", "AI", "Browsers", "Messaging", "Social", "Media", "Photos & Camera", "Games", "Work",
                "Dev & Security", "Tools", "Files", "App stores", "Travel", "Learn & Read", "News", "Shopping", "Money",
                "Health", "Smart Home", "System", "Other",
            ),
            DrawerModel.CHIP_ORDER.map { it.title },
        )
        assertEquals(AppCategory.entries.size, DrawerModel.CHIP_ORDER.size)
        // Saved names are unchanged.
        listOf("FLEET", "TOOLS", "SOCIAL", "MEDIA", "PRODUCTIVITY", "DEV", "MAPS", "READING", "FINANCE").forEach {
            assertTrue(it, AppCategory.entries.any { c -> c.name == it })
        }
    }

    @Test
    fun newCategoryPicksRoundTrip() {
        var picks = emptyMap<String, AppCategory>()
        picks = DrawerModel.withOverride(picks, "com.a", AppCategory.BROWSERS)
        picks = DrawerModel.withOverride(picks, "com.b", AppCategory.MESSAGING)
        picks = DrawerModel.withOverride(picks, "com.c", AppCategory.PHOTOS)
        picks = DrawerModel.withOverride(picks, "com.d", AppCategory.FILES)
        picks = DrawerModel.withOverride(picks, "com.e", AppCategory.TOOLS)
        assertEquals(picks, DrawerModel.decodeOverrides(DrawerModel.encodeOverrides(picks)))
    }
}
