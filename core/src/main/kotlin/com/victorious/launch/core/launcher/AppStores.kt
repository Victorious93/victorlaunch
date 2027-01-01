package com.victorious.launch.core.launcher

/** One app store installed on the phone. */
data class AppStore(val packageName: String, val label: String)

/**
 * The store button on the search bar: open the store you picked, the only one you have, or ask
 * which. Stores are found by Android's app-market category and market:// links, plus a short list
 * of well-known stores that don't declare either.
 */
object AppStores {
    /** Stores that may not declare CATEGORY_APP_MARKET; only used when they are installed. */
    val KNOWN: Map<String, String> =
        mapOf(
            "com.victorious.store" to "Victorious Store",
            "com.victorious.store.debug" to "Victorious Store (debug)",
            "com.android.vending" to "Google Play Store",
            "org.fdroid.fdroid" to "F-Droid",
            "org.fdroid.basic" to "F-Droid Basic",
            "com.looker.droidify" to "Droid-ify",
            "com.machiav3lli.fdroid" to "Neo Store",
            "com.aurora.store" to "Aurora Store",
            "dev.imranr.obtainium" to "Obtainium",
            "com.sec.android.app.samsungapps" to "Galaxy Store",
            "com.amazon.venezia" to "Amazon Appstore",
            "com.huawei.appmarket" to "AppGallery",
            "com.xiaomi.market" to "GetApps",
            "com.heytap.market" to "App Market",
        )

    sealed interface Choice {
        data class Open(val store: AppStore) : Choice

        data class Ask(val stores: List<AppStore>) : Choice

        data object None : Choice
    }

    /** Merges what Android reported with known stores that are installed; no duplicates, sorted. */
    fun merge(discovered: List<AppStore>, installedPackages: Set<String>, ownPackage: String): List<AppStore> {
        val known = KNOWN.filterKeys { it in installedPackages }.map { (pkg, label) -> AppStore(pkg, label) }
        return (discovered + known)
            .filter { it.packageName != ownPackage }
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase() }
    }

    fun choose(stores: List<AppStore>, rememberedDefault: String?): Choice {
        stores.firstOrNull { it.packageName == rememberedDefault }?.let { return Choice.Open(it) }
        return when (stores.size) {
            0 -> Choice.None
            1 -> Choice.Open(stores.single())
            else -> Choice.Ask(stores)
        }
    }
}
