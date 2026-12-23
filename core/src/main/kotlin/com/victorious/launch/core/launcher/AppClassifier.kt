package com.victorious.launch.core.launcher

import com.victorious.launch.core.fleet.FleetInstallPins
import com.victorious.launch.core.fleet.KnownFleetApps

/**
 * Sorts apps into drawer categories.
 *
 * Order of evidence, strongest first:
 * 1. a category the user picked for the app (applied by the caller, see [DrawerModel.decodeOverrides]),
 * 2. fleet membership by exact package (never by the `com.victorious.` prefix, which the user's
 *    standalone apps share),
 * 3. a table of well-known packages,
 * 4. words in the app's label and package name,
 * 5. the category the app declares in its manifest (often wrong: AI chat apps, clocks and
 *    e-books declare "productivity" or "maps"), then the system flag.
 */
object AppClassifier {
    /** User's own apps that share the package prefix but are not fleet apps (user's words, Dec 2026). */
    val STANDALONE: Set<String> =
        setOf(
            "com.victorious.match",
            "com.victorious.victoryped",
            "com.victorious.akbaracademy",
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

    private val KNOWN: Map<String, AppCategory> =
        buildMap {
            fun put(cat: AppCategory, vararg pkgs: String) = pkgs.forEach { put(it, cat) }
            put(
                AppCategory.AI,
                "com.openai.chatgpt", "com.anthropic.claude", "com.google.android.apps.bard",
                "com.microsoft.copilot", "ai.perplexity.app.android", "ai.x.grok", "com.deepseek.chat",
                "com.quora.poe", "ai.character.app", "com.mistral.lechat", "app.base44",
            )
            put(
                AppCategory.SOCIAL,
                "com.whatsapp", "org.telegram.messenger", "org.thoughtcrime.securesms", "cx.ring",
                "com.discord", "com.reddit.frontpage", "com.facebook.katana", "com.facebook.orca",
                "com.instagram.android", "com.twitter.android", "com.instagram.barcelona", "com.snapchat.android",
                "com.zhiliaoapp.musically", "org.joinmastodon.android", "xyz.blueskyweb.app", "im.vector.app",
                "com.google.android.apps.messaging", "com.google.android.dialer", "com.google.android.contacts",
                "com.samsung.android.messaging", "com.viber.voip", "jp.naver.line.android", "com.tencent.mm",
            )
            put(
                AppCategory.MEDIA,
                "com.google.android.youtube", "com.google.android.apps.youtube.music", "com.spotify.music",
                "com.netflix.mediaclient", "com.google.android.apps.photos", "com.google.android.GoogleCamera",
                "com.android.camera2", "org.videolan.vlc", "tv.twitch.android.app", "com.plexapp.android",
                "org.jellyfin.mobile", "com.soundcloud.android", "com.amazon.avod.thirdpartyclient",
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
                "com.google.android.apps.nbu.files", "com.android.chrome", "org.mozilla.firefox", "com.brave.browser",
                "com.wireguard.android", "com.google.android.apps.translate", "com.android.vending",
                "com.google.android.apps.helprtc", "com.google.android.apps.walletnfcrel",
            )
            put(AppCategory.MAPS, "com.google.android.apps.maps", "com.waze", "com.ubercab", "me.lyft.android", "com.airbnb.android")
            put(AppCategory.READING, "com.amazon.kindle", "com.audible.application", "com.duolingo", "org.wikipedia", "com.google.android.apps.books")
            put(AppCategory.SHOPPING, "com.amazon.mShop.android.shopping", "com.ebay.mobile", "com.etsy.android", "com.walmart.android")
            put(AppCategory.FINANCE, "com.paypal.android.p2pmobile", "com.venmo", "com.squareup.cash", "com.coinbase.android", "com.robinhood.android")
            put(AppCategory.HEALTH, "com.google.android.apps.fitness", "com.strava", "com.myfitnesspal.android")
            put(AppCategory.SMART_HOME, "com.google.android.apps.chromecast.app", "com.amazon.dee.app", "com.samsung.android.oneconnect", "com.philips.lighting.hue2")
        }

    /** Checked in order; the first rule with a matching word wins. Words match label or package. */
    private val RULES: List<Pair<AppCategory, List<String>>> =
        listOf(
            AppCategory.AI to listOf("chatgpt", "openai", "claude", "anthropic", "gemini", "copilot", "perplexity", "grok", "deepseek", "ollama", "llm", "ai assistant", "ai chat", "base44"),
            AppCategory.READING to listOf("ebook", "e-book", "kindle", "epub", "audiobook", "academy", "learn", "course", "lesson", "quran", "bible", "dictionary", "wikipedia", "books"),
            AppCategory.DEV to listOf("github", "gitlab", "termux", "terminal", "ssh", "adb", "shizuku", "magisk", "kernelsu", "root", "apiclient", "api client", "http", "postman", "code", "devtool", "developer", "nethunter", "wireshark", "nmap", "packet", "pentest", "hacker", "2fa", "authenticator", "otp", "password", "bitwarden", "keepass", "aegis", "vault"),
            AppCategory.GAMES to listOf("game", "emulator", "dolphin", "retroarch", "ppsspp", "citra", "yuzu", "steam", "xbox", "playstation", "minecraft", "roblox", "harkinian", "arcade"),
            AppCategory.SOCIAL to listOf("whatsapp", "telegram", "signal", "messenger", "messag", "sms", "mms", "facebook", "instagram", "twitter", "discord", "reddit", "snapchat", "tiktok", "mastodon", "bluesky", "jami", "element", "matrix", "dialer", "phone", "contacts", "chat"),
            AppCategory.PRODUCTIVITY to listOf("docs", "sheets", "slides", "office", "word", "excel", "powerpoint", "calendar", "notes", "keep", "drive", "dropbox", "onedrive", "slack", "teams", "zoom", "meet", "chime", "notion", "obsidian", "todo", "task", "trello", "asana", "jira", "mail", "outlook", "pdf", "scanner", "joplin", "evernote"),
            AppCategory.MEDIA to listOf("music", "spotify", "youtube", "video", "camera", "gallery", "photo", "podcast", "player", "netflix", "vlc", "plex", "jellyfin", "twitch", "radio", "recorder"),
            AppCategory.MAPS to listOf("maps", "navigation", "uber", "lyft", "transit", "waze", "airbnb", "booking", "flight", "airline", "hotel", "travel", "trip"),
            AppCategory.FINANCE to listOf("bank", "wallet", "paypal", "venmo", "cash app", "coinbase", "binance", "kraken", "robinhood", "crypto", "finance", "budget", "invest", "stock"),
            AppCategory.SHOPPING to listOf("amazon shopping", "ebay", "etsy", "walmart", "aliexpress", "temu", "shein", "shopping"),
            AppCategory.HEALTH to listOf("fitness", "health", "workout", "strava", "sleep", "meditat", "calm", "headspace", "pedometer"),
            AppCategory.SMART_HOME to listOf("smart home", "smartthings", "alexa", "homeassistant", "home assistant", "philips hue", "nest", "tuya"),
            AppCategory.NEWS to listOf("news", "rss", "flipboard", "feedly"),
            AppCategory.TOOLS to listOf("calculator", "clock", "alarm", "files", "filemanager", "file manager", "settings", "keyboard", "gboard", "launcher", "flashlight", "torch", "compass", "weather", "translate", "qr", "barcode", "vpn", "wifi", "network", "connection", "browser", "chrome", "firefox", "backup", "battery", "cleaner", "shortcut", "help", "search", "hermit", "feedback"),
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
    ): AppCategory {
        if (packageName in fleetPackages) return AppCategory.FLEET
        KNOWN[packageName]?.let { return it }
        val pkgWords = packageName.lowercase().replace('_', '.')
        val labelWords = label.lowercase()
        RULES.forEach { (cat, words) ->
            if (words.any { matches(labelWords, it) || matchesPackage(pkgWords, it) }) return cat
        }
        when (androidCategory) {
            CAT_GAME -> return AppCategory.GAMES
            CAT_AUDIO, CAT_VIDEO, CAT_IMAGE -> return AppCategory.MEDIA
            CAT_SOCIAL -> return AppCategory.SOCIAL
            CAT_NEWS -> return AppCategory.NEWS
            CAT_MAPS -> return AppCategory.MAPS
            CAT_PRODUCTIVITY -> return AppCategory.PRODUCTIVITY
            CAT_ACCESSIBILITY -> return AppCategory.TOOLS
        }
        return if (isSystem) AppCategory.SYSTEM else AppCategory.OTHER
    }

    /** A label matches a word at a word start ("Kubernetes eBook" has "ebook", "Notebook" has no "books"). */
    private fun matches(label: String, word: String): Boolean {
        if (label.isEmpty()) return false
        var from = 0
        while (true) {
            val at = label.indexOf(word, from)
            if (at < 0) return false
            if (at == 0 || !label[at - 1].isLetterOrDigit()) return true
            from = at + 1
        }
    }

    /**
     * Package segments are matched whole, or by their start for words of 4+ letters ("messenger"
     * starts with "messag"), so "barcode" is not "code" and "qr" never matches inside a name.
     */
    private fun matchesPackage(pkg: String, word: String): Boolean {
        if (' ' in word) return false
        return pkg.split('.').any { seg -> seg == word || (word.length >= 4 && seg.startsWith(word)) }
    }
}
