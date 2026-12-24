package com.victorious.launch.mods

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/** What a release asset is: an app to install, or a root module zip for Magisk / KernelSU / APatch. */
enum class ModsAssetKind { APK, MODULE_ZIP }

/**
 * Where a tool's download comes from: a GitHub repo's latest release. [maintained] marks the
 * fork that still ships builds; the original LSPosed and LSPatch repos are archived.
 */
data class ModsSource(
    val tool: ModsTool,
    val owner: String,
    val repo: String,
    val label: String,
    val maintained: Boolean,
    val kind: ModsAssetKind,
) {
    val apiUrl: String get() = "https://api.github.com/repos/$owner/$repo/releases/latest"
    val releasesPage: String get() = "https://github.com/$owner/$repo/releases"
}

data class ReleaseAsset(val name: String, val url: String, val sizeBytes: Long, val sha256: String?)

data class ReleaseInfo(val tag: String, val assets: List<ReleaseAsset>)

object ModsDownloads {
    /** Largest file accepted (an LSPatch manager is about 10 MB, an LSPosed zip a few MB). */
    const val MAX_BYTES = 120L * 1024 * 1024
    const val API_MAX_BYTES = 512L * 1024

    /**
     * Every download source, in one place. The first source of a tool is the default.
     * Vector-V (Victorious93/Vector-V) and LSPatch-V (Victorious93/LSPatch-V) are the user's own
     * forks; until they publish releases, VictorLaunch downloads from JingMatrix's Vector (the
     * maintained LSPosed) and LSPatch. Switching is one line each: put the fork first.
     */
    val SOURCES: List<ModsSource> =
        listOf(
            ModsSource(ModsTool.LSPOSED, "JingMatrix", "Vector", "JingMatrix Vector builds (Vector-V has no release yet)", true, ModsAssetKind.MODULE_ZIP),
            ModsSource(ModsTool.LSPOSED, "LSPosed", "LSPosed", "Original (archived)", false, ModsAssetKind.MODULE_ZIP),
            ModsSource(ModsTool.LSPATCH, "JingMatrix", "LSPatch", "JingMatrix LSPatch builds (LSPatch-V has no release yet)", true, ModsAssetKind.APK),
            ModsSource(ModsTool.LSPATCH, "LSPosed", "LSPatch", "Original (archived)", false, ModsAssetKind.APK),
            ModsSource(ModsTool.GETO, "JackEblan", "Geto", "Geto releases", true, ModsAssetKind.APK),
            ModsSource(ModsTool.MMRL, "MMRLApp", "MMRL", "MMRL releases", true, ModsAssetKind.APK),
        )

    fun sources(tool: ModsTool): List<ModsSource> = SOURCES.filter { it.tool == tool }

    private val json = Json { ignoreUnknownKeys = true }

    /** Reads GitHub's "latest release" answer. Assets without an https link are dropped. */
    fun parseRelease(raw: String): ReleaseInfo {
        val obj = json.parseToJsonElement(raw) as? JsonObject ?: throw IllegalArgumentException("not a release")
        val tag = obj["tag_name"]?.jsonPrimitive?.content ?: throw IllegalArgumentException("release has no tag")
        val assets =
            (obj["assets"] as? JsonArray).orEmpty().mapNotNull { el ->
                val a = el as? JsonObject ?: return@mapNotNull null
                val name = a["name"]?.jsonPrimitive?.content ?: return@mapNotNull null
                val url = a["browser_download_url"]?.jsonPrimitive?.content ?: return@mapNotNull null
                if (!url.startsWith("https://")) return@mapNotNull null
                val size = a["size"]?.jsonPrimitive?.longOrNull ?: 0L
                ReleaseAsset(name, url, size, parseDigest(a["digest"]?.jsonPrimitive?.content))
            }
        return ReleaseInfo(tag, assets)
    }

    /** GitHub writes asset digests as "sha256:<64 hex>". Anything else counts as no digest. */
    fun parseDigest(raw: String?): String? {
        val m = Regex("^sha256:([0-9a-fA-F]{64})$").find(raw?.trim() ?: return null) ?: return null
        return m.groupValues[1].lowercase()
    }

    /**
     * The file to fetch: for an app, a release APK (the manager, never a debug build); for
     * LSPosed, the Zygisk release zip (not Riru, not debug). Null when the release has none.
     */
    fun pickAsset(release: ReleaseInfo, source: ModsSource): ReleaseAsset? {
        val usable = release.assets.filter { isAllowedAssetUrl(it.url, source) && it.sizeBytes in 1..MAX_BYTES }
        fun String.debug() = lowercase().contains("debug")
        return when (source.kind) {
            ModsAssetKind.APK -> {
                val apks = usable.filter { it.name.lowercase().endsWith(".apk") && !it.name.debug() }
                apks.firstOrNull { it.name.lowercase().contains("manager") }
                    ?: apks.firstOrNull { it.name.lowercase().contains("universal") }
                    ?: apks.firstOrNull { it.name.lowercase().contains("arm64") }
                    ?: apks.firstOrNull()
            }
            ModsAssetKind.MODULE_ZIP -> {
                val zips = usable.filter { it.name.lowercase().endsWith(".zip") && !it.name.debug() && !it.name.lowercase().contains("riru") }
                zips.firstOrNull { it.name.lowercase().contains("zygisk") } ?: zips.firstOrNull()
            }
        }
    }

    /** Only release downloads from the source's own repo, over https. */
    fun isAllowedAssetUrl(url: String, source: ModsSource): Boolean {
        val m = Regex("^https://github\\.com/([A-Za-z0-9_.-]+)/([A-Za-z0-9_.-]+)/releases/download/[^?#\\s]+$").find(url) ?: return false
        val (owner, repo) = m.destructured
        return owner.equals(source.owner, ignoreCase = true) && repo.equals(source.repo, ignoreCase = true)
    }

    /** Hosts a download may pass through: the API, release pages and GitHub's file storage. */
    fun isAllowedHost(host: String): Boolean {
        val h = host.lowercase()
        return h == "api.github.com" || h == "github.com" || h == "objects.githubusercontent.com" || h == "release-assets.githubusercontent.com"
    }

    /** A safe file name for the saved copy: letters, digits, dot, dash and underscore only. */
    fun safeFileName(name: String): String = name.replace(Regex("[^A-Za-z0-9._-]"), "_").take(120).ifBlank { "download" }

    /** True when the file matches the published digest, or when no digest was published. */
    fun digestOk(expected: String?, actualHex: String): Boolean = expected == null || expected.equals(actualHex, ignoreCase = true)
}
