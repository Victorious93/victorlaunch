package com.victorious.launch.audio

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject

internal const val FAVORITES = "Favorites"
internal typealias Playlists = Map<String, List<String>>

internal fun encodeLists(lists: Playlists): String = JSONObject().apply {
    lists.forEach { (name, ids) -> put(name, JSONArray(ids)) }
}.toString()

internal fun decodeLists(data: String): Playlists {
    val json = JSONObject(data)
    return json.keys().asSequence().associateWith { name ->
        val entries = json.getJSONArray(name)
        List(entries.length()) { entries.getString(it) }
    }
}

internal fun grantFor(uri: Uri): Uri =
    if (DocumentsContract.isTreeUri(uri)) {
        DocumentsContract.buildTreeDocumentUri(requireNotNull(uri.authority), DocumentsContract.getTreeDocumentId(uri))
    } else uri

/** Read only the selected directory, never traverse unrelated folders. Call on IO. */
internal suspend fun Context.scanMusic(tree: Uri): List<Uri> {
    val root = DocumentsContract.getTreeDocumentId(tree)
    val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, root)
    val projection = arrayOf(
        DocumentsContract.Document.COLUMN_DOCUMENT_ID,
        DocumentsContract.Document.COLUMN_MIME_TYPE,
        DocumentsContract.Document.COLUMN_DISPLAY_NAME,
    )
    val found = mutableListOf<Pair<String, Uri>>()
    requireNotNull(contentResolver.query(children, projection, null, null, null)).use { rows ->
        while (rows.moveToNext()) {
            currentCoroutineContext().ensureActive()
            if (rows.getString(1)?.startsWith("audio/") != true) continue
            found.add(rows.getString(2).orEmpty() to DocumentsContract.buildDocumentUriUsingTree(tree, rows.getString(0)))
            if (found.size > MAX_TRACKS) break
        }
    }
    return found.sortedBy { it.first.lowercase() }.map { it.second }
}

internal class MusicLibrary(context: Context) {
    private val prefs = context.getSharedPreferences("music-library", Context.MODE_PRIVATE)
    private val resolver = context.contentResolver

    fun load(): Playlists = decodeLists(prefs.getString("lists", "{}") ?: "{}")

    /** Refuse partial saves. Track only grants this library acquired. */
    suspend fun change(name: String, tracks: List<String>?, toggle: Boolean = false): Playlists = lock.withLock {
        require(name.isNotBlank() && name.length <= 60)
        val lists = load().toMutableMap()
        val next = if (toggle) {
            val id = requireNotNull(tracks).single()
            val previous = lists[FAVORITES].orEmpty()
            if (id in previous) previous - id else previous + id
        } else {
            if (tracks != null) require(name !in lists && !name.equals(FAVORITES, true)) { "Choose another playlist name." }
            tracks.orEmpty()
        }
        require(next.size <= MAX_TRACKS) { "Save up to $MAX_TRACKS songs at a time." }
        if (next.isEmpty()) lists.remove(name) else lists[name] = next
        val owned = prefs.getStringSet("owned", emptySet()).orEmpty().toMutableSet()
        val existing = resolver.persistedUriPermissions.filter { it.isReadPermission }.map { it.uri }.toSet()
        val acquired = mutableSetOf<Uri>()
        val needed = lists.values.flatten().map { grantFor(Uri.parse(it)).toString() }.toSet()
        val obsolete = owned - needed
        try {
            val additions = if (toggle) next - load()[FAVORITES].orEmpty().toSet() else next
            for (id in additions) {
                val uri = Uri.parse(id)
                require(uri.scheme == "content")
                val grant = grantFor(uri)
                if (grant !in existing && grant !in acquired) {
                    resolver.takePersistableUriPermission(grant, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    acquired += grant
                    owned += grant.toString()
                }
            }
            check(prefs.edit().putString("lists", encodeLists(lists)).putStringSet("owned", owned - obsolete).commit())
        } catch (e: Exception) {
            acquired.forEach { release(it) }
            throw e
        }
        obsolete.forEach { release(Uri.parse(it)) }
        lists
    }

    private fun release(uri: Uri) {
        runCatching { resolver.releasePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
    }

    private companion object { val lock = Mutex() }
}
