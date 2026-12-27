package com.victorious.launch.core.launcher

import com.victorious.launch.core.fleet.FleetInstallPins
import com.victorious.launch.core.fleet.KnownFleetApps

/**
 * What Android itself says an app is for, found once per app-list scan from intents and roles
 * (see AppCatalog): browsers, messaging/phone/contacts, gallery/camera, maps and email apps.
 */
data class RoleHints(
    val browsers: Set<String> = emptySet(),
    val messaging: Set<String> = emptySet(),
    val photos: Set<String> = emptySet(),
    val maps: Set<String> = emptySet(),
    val email: Set<String> = emptySet(),
) {
    companion object {
        val NONE = RoleHints()
    }
}

/**
 * Sorts apps into drawer categories. Fleet membership is separate (see [isFleetApp]): a fleet app
 * shows under Fleet and under its normal category.
 *
 * Order of evidence, strongest first:
 * 1. a category the user picked for the app (applied by the caller, see [DrawerModel.decodeOverrides]),
 * 2. the user's Victorious Arcade games by exact package ([ARCADE_PACKAGES]),
 * 3. what Android says the app handles ([RoleHints]): browsers, messaging, photos & camera, maps, email,
 * 4. app stores in [AppStores.KNOWN] and [MORE_STORES], then a table of well-known packages,
 *    then apps that Android lists as app markets (`marketPackages`, from CATEGORY_APP_MARKET),
 * 5. plain names (AI assistants, e-books, academies), then the category the app declares in its manifest,
 * 6. whole words in the app's label and package name,
 * 7. the system flag, else Other.
 */
object AppClassifier {
    /** User's own apps that share the package prefix but are not fleet apps (user's words, Dec 2026). */
    val STANDALONE: Set<String> =
        setOf(
            "com.victorious.match",
            "com.victorious.victoryped",
            "com.victorious.akbaracademy",
        )

    /**
     * The user's gaming apps ("Victorious Arcade", kept apart from the fleet; user's words, Dec 2026),
     * by the application ids their repos build. BOZ is in that group but the user asked to keep it out
     * of the Arcade folder, so its packages are never listed here.
     * - Dolphin-V: `org.dolphinemu.dolphinemu` (keeps upstream Dolphin's id; `.debug` on debug builds)
     * - Vita3K-Android-V: `org.vita3k.emulator` (`.debug` on debug builds)
     * - Shipwright-Ports-V (Ship of Harkinian): `com.linkzenic.soh`, test APKs `com.linkzenic.soh.touchcontroltest`
     * - VictorLink64: `org.victoriousframework.victorlink64` (`.debug` on debug builds)
     * - victorops-zombies (Victor Zombies): `com.victorious.zombie`
     * Dolphin and Vita3K keep their upstream ids, so the upstream apps land in Arcade too.
     */
    val ARCADE_PACKAGES: Set<String> =
        setOf(
            "org.dolphinemu.dolphinemu",
            "org.dolphinemu.dolphinemu.debug",
            "org.vita3k.emulator",
            "org.vita3k.emulator.debug",
            "com.linkzenic.soh",
            "com.linkzenic.soh.touchcontroltest",
            "org.victoriousframework.victorlink64",
            "org.victoriousframework.victorlink64.debug",
            "com.victorious.zombie",
        )

    /**
     * App stores and repository clients beyond the search bar's list ([AppStores.KNOWN]). Android has
     * no "app store" flag in the manifest, so stores are found by package, by CATEGORY_APP_MARKET, and
     * by store words in the label.
     */
    val MORE_STORES: Set<String> =
        setOf(
            "app.accrescent.client", "foundation.e.apps", "app.grapheneos.apps", "com.uptodown", "com.apkpure.aegon",
            "com.apkmirror.helper.prod", "com.oppo.market", "com.bbk.appstore", "com.qooapp.qoohelper", "com.taptap.global",
        )

    /** Fleet helpers that belong in another tab (Termux is a dev tool the fleet depends on). */
    private val NOT_IN_FLEET_TAB: Set<String> = setOf("com.termux")

    /** Packages shown under Fleet when no fleet feed has been read yet. */
    val FLEET_PACKAGES: Set<String> =
        (KnownFleetApps.ALL.flatMap { it.packages } + FleetInstallPins.INSTALL.keys)
            .toSet() - STANDALONE - NOT_IN_FLEET_TAB

    /** [FLEET_PACKAGES] plus the application ids of the last fleet feed, minus standalone apps. */
    fun fleetPackages(feedApplicationIds: Collection<String>): Set<String> =
        FLEET_PACKAGES + feedApplicationIds.toSet() - STANDALONE - NOT_IN_FLEET_TAB

    /** True when [packageName] belongs under the Fleet chip (it also keeps its normal category). */
    fun isFleetApp(packageName: String, fleetPackages: Set<String> = FLEET_PACKAGES): Boolean =
        packageName in fleetPackages && packageName !in ARCADE_PACKAGES

    private val KNOWN: Map<String, AppCategory> =
        buildMap {
            fun put(cat: AppCategory, vararg pkgs: String) = pkgs.forEach { put(it, cat) }
            put(
                AppCategory.AI,
                "com.openai.chatgpt", "com.anthropic.claude", "com.google.android.apps.bard",
                "com.microsoft.copilot", "ai.perplexity.app.android", "ai.x.grok", "com.deepseek.chat",
                "com.quora.poe", "ai.character.app", "com.mistral.lechat", "app.base44",
                "ai.droidcommand.app", "ai.hackerai.companion",
            )
            put(
                AppCategory.BROWSERS,
                "com.android.chrome", "com.chrome.beta", "com.chrome.dev", "com.chrome.canary",
                "org.mozilla.firefox", "org.mozilla.firefox_beta", "org.mozilla.focus", "org.mozilla.fenix",
                "com.brave.browser", "com.brave.browser_beta", "com.brave.browser_nightly",
                "com.microsoft.emmx", "com.microsoft.emmx.beta", "com.duckduckgo.mobile.android",
                "com.opera.browser", "com.opera.browser.beta", "com.opera.mini.native", "com.opera.mini.native.beta",
                "com.opera.gx", "com.sec.android.app.sbrowser", "com.sec.android.app.sbrowser.beta",
                "com.vivaldi.browser", "com.kiwibrowser.browser", "org.torproject.torbrowser", "org.torproject.torbrowser_alpha",
                "org.cromite.cromite", "mark.via.gp", "com.victorious.browser", "com.UCMobile.intl",
                "org.bromite.bromite", "org.mozilla.klar", "com.yandex.browser", "acr.browser.lightning",
                "org.mozilla.rocket", "com.ecosia.android", "com.qwant.liberty", "org.mozilla.fennec_fdroid",
            )
            put(
                AppCategory.MESSAGING,
                "com.whatsapp", "com.whatsapp.w4b", "org.telegram.messenger", "org.telegram.messenger.web",
                "org.thoughtcrime.securesms", "org.thoughtcrime.securesms.lab", "cx.ring",
                "com.facebook.orca", "com.facebook.mlite", "com.google.android.apps.messaging",
                "com.samsung.android.messaging", "com.viber.voip", "jp.naver.line.android", "com.tencent.mm",
                "im.vector.app", "org.telegram.plus", "ch.threema.app", "com.skype.raider",
                "com.google.android.apps.tachyon", "com.discord",
                // Phone, dialer and contacts.
                "com.google.android.dialer", "com.google.android.contacts", "com.android.dialer", "com.android.contacts",
                "com.samsung.android.dialer", "com.samsung.android.app.contacts", "com.android.server.telecom",
                "com.victorious.sms",
            )
            put(
                AppCategory.SOCIAL,
                "com.reddit.frontpage", "com.facebook.katana", "com.facebook.lite",
                "com.instagram.android", "com.twitter.android", "com.instagram.barcelona", "com.snapchat.android",
                "com.zhiliaoapp.musically", "org.joinmastodon.android", "xyz.blueskyweb.app", "com.linkedin.android",
                "com.pinterest",
            )
            put(
                AppCategory.MEDIA,
                "com.google.android.youtube", "com.google.android.apps.youtube.music", "com.spotify.music",
                "com.netflix.mediaclient", "org.videolan.vlc", "tv.twitch.android.app", "com.plexapp.android",
                "org.jellyfin.mobile", "com.soundcloud.android", "com.amazon.avod.thirdpartyclient",
            )
            put(
                AppCategory.PHOTOS,
                "com.google.android.apps.photos", "com.google.android.GoogleCamera", "com.android.camera2",
                "com.android.camera", "com.sec.android.app.camera", "com.sec.android.gallery3d",
                "com.google.android.apps.photosgo", "org.fossify.gallery", "com.simplemobiletools.gallery.pro",
                "com.google.android.apps.photos.scanner", "com.victorious.cam",
            )
            put(
                AppCategory.FILES,
                "com.google.android.apps.nbu.files", "com.google.android.documentsui", "com.android.documentsui",
                "pl.solidexplorer2", "com.mixplorer", "com.mixplorer.silver", "com.estrongs.android.pop",
                "com.sec.android.app.myfiles", "ai.victorious.filemanager", "ai.victorious.filemanager.debug",
                "com.ghisler.android.TotalCommander", "me.zhanghai.android.files", "com.amaze.filemanager",
                "ru.zdevs.zarchiver", "com.lonelycatgames.Xplore", "nextapp.fx", "com.speedsoftware.explorer",
                "com.alphainventor.filemanager",
            )
            put(
                AppCategory.GAMES,
                "com.google.android.play.games", "org.dolphinemu.dolphinemu", "com.retroarch",
                "org.ppsspp.ppsspp", "com.valvesoftware.android.steam.community", "com.microsoft.xboxone.smartglass",
            )
            put(
                AppCategory.PRODUCTIVITY,
                "com.google.android.calendar", "com.google.android.apps.docs", "com.google.android.apps.docs.editors.docs",
                "com.google.android.apps.docs.editors.sheets", "com.google.android.apps.docs.editors.slides",
                "com.google.android.keep", "com.google.android.gm", "com.dropbox.android", "com.microsoft.office.outlook",
                "com.microsoft.teams", "com.Slack", "us.zoom.videomeetings", "com.amazon.chime", "notion.id",
                "md.obsidian", "com.todoist", "net.cozic.joplin", "com.microsoft.skydrive", "ch.protonmail.android",
            )
            put(
                AppCategory.DEV,
                "com.github.android", "com.termux", "moe.shizuku.privileged.api", "com.twofasapp",
                "com.google.android.apps.authenticator2", "com.beemdevelopment.aegis", "com.x8bit.bitwarden",
                "ch.rmy.android.http_shortcuts", "com.topjohnwu.magisk", "me.weishu.kernelsu", "com.offsec.nethunter",
                "com.overlook.android.fing", "com.gitlab.android",
            )
            put(
                AppCategory.TOOLS,
                "com.google.android.deskclock", "com.android.deskclock", "com.google.android.calculator",
                "com.android.calculator2", "com.android.settings", "com.google.android.googlequicksearchbox",
                "com.google.android.inputmethod.latin", "com.google.android.apps.subscriptions.red",
                "com.wireguard.android", "com.google.android.apps.translate",
                "com.google.android.apps.helprtc",
            )
            put(AppCategory.MAPS, "com.google.android.apps.maps", "com.waze", "com.ubercab", "me.lyft.android", "com.airbnb.android")
            put(AppCategory.READING, "com.amazon.kindle", "com.audible.application", "com.duolingo", "org.wikipedia", "com.google.android.apps.books")
            put(
                AppCategory.SHOPPING,
                "com.amazon.mShop.android.shopping", "com.ebay.mobile", "com.etsy.android", "com.walmart.android",
                "com.ubercab.eats", "com.dd.doordash", "com.grubhub.android",
            )
            put(
                AppCategory.FINANCE,
                "com.paypal.android.p2pmobile", "com.venmo", "com.squareup.cash", "com.coinbase.android", "com.robinhood.android",
                "com.google.android.apps.walletnfcrel",
            )
            put(AppCategory.HEALTH, "com.google.android.apps.fitness", "com.strava", "com.myfitnesspal.android")
            put(AppCategory.SMART_HOME, "com.google.android.apps.chromecast.app", "com.amazon.dee.app", "com.samsung.android.oneconnect", "com.philips.lighting.hue2")
        }

    /** Checked in order; the first rule with a matching whole word wins. Words match label or package. */
    private val RULES: List<Pair<AppCategory, List<String>>> =
        listOf(
            AppCategory.APP_STORES to listOf("app store", "appstore", "f-droid", "droid-ify", "droidify", "obtainium", "aurora store", "app market", "appmarket", "appgallery", "app gallery", "neo store"),
            AppCategory.AI to listOf("chatgpt", "openai", "claude", "anthropic", "gemini", "copilot", "perplexity", "grok", "deepseek", "ollama", "llm", "ai assistant", "ai chat", "base44"),
            AppCategory.BROWSERS to listOf("browser", "chrome", "firefox", "chromium", "vivaldi", "opera mini", "duckduckgo"),
            AppCategory.FILES to listOf("files", "file manager", "filemanager", "file explorer", "explorer", "my files"),
            AppCategory.READING to listOf("ebook", "e-book", "kindle", "epub", "audiobook", "academy", "lesson", "quran", "bible", "dictionary", "wikipedia", "books"),
            AppCategory.DEV to listOf("github", "gitlab", "termux", "terminal", "ssh", "adb", "shizuku", "magisk", "kernelsu", "apiclient", "api client", "http", "postman", "devtool", "developer", "nethunter", "wireshark", "nmap", "packet", "pentest", "hacker", "2fa", "authenticator", "otp", "password", "bitwarden", "keepass", "aegis"),
            AppCategory.GAMES to listOf("game", "emulator", "dolphin", "retroarch", "ppsspp", "citra", "yuzu", "steam", "xbox", "playstation", "minecraft", "roblox", "harkinian", "arcade"),
            AppCategory.SHOPPING to listOf("amazon shopping", "ebay", "etsy", "walmart", "aliexpress", "temu", "shein", "shopping", "uber eats", "doordash", "grubhub", "food delivery"),
            AppCategory.MESSAGING to listOf("whatsapp", "telegram", "messenger", "messaging", "messages", "sms", "mms", "jami", "dialer", "phone", "contacts", "chat"),
            AppCategory.SOCIAL to listOf("facebook", "instagram", "twitter", "discord", "reddit", "snapchat", "tiktok", "mastodon", "bluesky", "linkedin", "pinterest"),
            AppCategory.PRODUCTIVITY to listOf("docs", "sheets", "slides", "office", "microsoft word", "excel", "powerpoint", "calendar", "notes", "google drive", "dropbox", "onedrive", "slack", "teams", "zoom", "meet", "chime", "notion", "obsidian", "todo", "to-do", "tasks", "trello", "asana", "jira", "mail", "email", "outlook", "pdf", "joplin", "evernote"),
            AppCategory.PHOTOS to listOf("camera", "gallery", "photo", "photos", "pictures"),
            AppCategory.MEDIA to listOf("music", "spotify", "youtube", "video", "podcast", "player", "netflix", "vlc", "plex", "jellyfin", "twitch", "recorder"),
            AppCategory.MAPS to listOf("maps", "navigation", "lyft", "transit", "waze", "airbnb", "booking", "flight", "airline", "hotel", "travel"),
            AppCategory.FINANCE to listOf("bank", "wallet", "paypal", "venmo", "cash app", "coinbase", "binance", "kraken", "robinhood", "crypto", "finance", "budget", "invest", "stock"),
            AppCategory.HEALTH to listOf("fitness", "health", "workout", "strava", "sleep", "meditation", "calm", "headspace", "pedometer"),
            AppCategory.SMART_HOME to listOf("smart home", "smartthings", "alexa", "homeassistant", "home assistant", "philips hue", "nest", "tuya"),
            AppCategory.NEWS to listOf("news", "rss", "flipboard", "feedly"),
            AppCategory.TOOLS to listOf("calculator", "clock", "alarm", "settings", "keyboard", "gboard", "launcher", "flashlight", "torch", "compass", "weather", "translate", "qr", "barcode", "vpn", "wifi", "network", "connection", "backup", "battery", "cleaner", "shortcut", "help", "search", "hermit", "feedback"),
        )

    /** Plain-name rules checked before the declared category. */
    private val STRONG_NAME_RULES: List<Pair<AppCategory, List<String>>> =
        listOf(
            AppCategory.AI to listOf("chatgpt", "openai", "claude", "anthropic", "gemini", "copilot", "perplexity", "grok", "deepseek", "ollama", "llm", "ai assistant", "ai chat", "base44"),
            AppCategory.READING to listOf("ebook", "e-book", "kindle", "epub", "audiobook", "academy"),
            AppCategory.DEV to listOf("apiclient", "api client"),
            AppCategory.TOOLS to listOf("hermit"),
        )

    /**
     * A few deliberate word starts, matched only at the start of a word: "coding" and "coder" are
     * dev words, "meditate" is health. Everything else matches whole words only.
     */
    private val STEMS: Map<AppCategory, List<String>> =
        mapOf(
            AppCategory.DEV to listOf("coding"),
            AppCategory.HEALTH to listOf("meditat"),
        )

    // android.content.pm.ApplicationInfo.CATEGORY_* values (stable public constants).
    private const val CAT_GAME = 0
    private const val CAT_AUDIO = 1
    private const val CAT_VIDEO = 2
    private const val CAT_IMAGE = 3
    private const val CAT_SOCIAL = 4
    private const val CAT_NEWS = 5
    private const val CAT_MAPS = 6
    private const val CAT_PRODUCTIVITY = 7
    private const val CAT_ACCESSIBILITY = 8

    fun categorize(
        packageName: String,
        label: String = "",
        androidCategory: Int? = null,
        isSystem: Boolean = false,
        fleetPackages: Set<String> = FLEET_PACKAGES,
        marketPackages: Set<String> = emptySet(),
        roles: RoleHints = RoleHints.NONE,
    ): AppCategory {
        if (packageName in ARCADE_PACKAGES) return AppCategory.ARCADE
        // Android's own idea of what the app is for. Stores keep their tab even if they open web links.
        val store = packageName in AppStores.KNOWN || packageName in MORE_STORES || packageName in marketPackages
        if (!store) {
            when (packageName) {
                in roles.browsers -> return AppCategory.BROWSERS
                in roles.messaging -> return AppCategory.MESSAGING
                in roles.photos -> return AppCategory.PHOTOS
                in roles.maps -> return AppCategory.MAPS
                in roles.email -> return AppCategory.PRODUCTIVITY
            }
        }
        if (packageName in AppStores.KNOWN || packageName in MORE_STORES) return AppCategory.APP_STORES
        KNOWN[packageName]?.let { return it }
        if (packageName in marketPackages) return AppCategory.APP_STORES
        val pkgWordsEarly = packageName.lowercase().replace('_', '.')
        val labelWordsEarly = label.lowercase()
        val pkgWords = pkgWordsEarly
        val labelWords = labelWordsEarly
        // Names that say plainly what an app is (an AI assistant, an e-book, an academy) beat the
        // category it declares, which AI chat apps, e-books and clocks often get wrong.
        STRONG_NAME_RULES.forEach { (cat, words) ->
            if (words.any { matches(labelWordsEarly, it) || matchesPackage(pkgWordsEarly, it) }) return cat
        }
        when (androidCategory) {
            CAT_GAME -> return AppCategory.GAMES
            CAT_AUDIO, CAT_VIDEO -> return AppCategory.MEDIA
            CAT_IMAGE -> return AppCategory.PHOTOS
            CAT_SOCIAL -> return AppCategory.SOCIAL
            CAT_NEWS -> return AppCategory.NEWS
            CAT_MAPS -> return AppCategory.MAPS
            CAT_PRODUCTIVITY -> return AppCategory.PRODUCTIVITY
            CAT_ACCESSIBILITY -> return AppCategory.TOOLS
        }
        RULES.forEach { (cat, words) ->
            if (words.any { matches(labelWords, it) || matchesPackage(pkgWords, it) }) return cat
        }
        STEMS.forEach { (cat, stems) ->
            if (stems.any { startsWord(labelWords, it) || pkgWords.split('.').any { seg -> seg.startsWith(it) } }) return cat
        }
        return if (isSystem) AppCategory.SYSTEM else AppCategory.OTHER
    }

    private fun isWordChar(c: Char) = c.isLetterOrDigit()

    /** True when [word] (or phrase) appears in [label] as whole words. */
    private fun matches(label: String, word: String): Boolean {
        if (label.isEmpty() || word.isEmpty()) return false
        var from = 0
        while (true) {
            val at = label.indexOf(word, from)
            if (at < 0) return false
            val end = at + word.length
            val startOk = at == 0 || !isWordChar(label[at - 1])
            val endOk = end == label.length || !isWordChar(label[end]) ||
                // A plain plural: "browsers", "photos".
                (label[end] == 's' && (end + 1 == label.length || !isWordChar(label[end + 1])))
            if (startOk && endOk) return true
            from = at + 1
        }
    }

    private fun startsWord(label: String, stem: String): Boolean {
        var from = 0
        while (true) {
            val at = label.indexOf(stem, from)
            if (at < 0) return false
            if (at == 0 || !isWordChar(label[at - 1])) return true
            from = at + 1
        }
    }

    /**
     * Package segments match whole words only ("barcode" is not "code", "qr" never matches inside a
     * name). A segment may carry a trailing "s" or a trailing number ("browsers", "browser2").
     */
    private fun matchesPackage(pkg: String, word: String): Boolean {
        // Phrases and hyphenated words ("f-droid") match labels only; a package segment "fdroid" is
        // often just an app's own F-Droid build.
        if (' ' in word || '-' in word) return false
        return pkg.split('.').any { seg ->
            seg == word || seg == word + "s" || (seg.startsWith(word) && seg.length > word.length && seg.drop(word.length).all { it.isDigit() })
        }
    }
}
