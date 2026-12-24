package com.victorious.launch.island.vault

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import com.victorious.launch.core.vault.VaultFormat
import com.victorious.launch.core.vault.VaultSealer
import java.io.File
import java.util.UUID

/** One file in the vault folder: its document, and its name if Island's key opens it. */
data class VaultEntry(val document: Uri, val name: String?, val sizeBytes: Long)

/**
 * The Island vault, run only by Island's copy of VictorLaunch. Files are encrypted with [KeystoreSealer] into a folder the
 * owner picks (for example on the SD card). Nothing in the folder is readable once Island is erased.
 */
class IslandVault(private val context: Context, private val sealer: () -> VaultSealer = { KeystoreSealer() }) {
    private val prefs = context.getSharedPreferences("island_vault", Context.MODE_PRIVATE)

    fun folder(): Uri? = prefs.getString(KEY_TREE, null)?.let(Uri::parse)

    /** Keeps access to [tree] across restarts. */
    fun setFolder(tree: Uri) {
        context.contentResolver.takePersistableUriPermission(
            tree,
            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
        )
        prefs.edit().putString(KEY_TREE, tree.toString()).apply()
    }

    fun list(): List<VaultEntry> {
        val tree = folder() ?: return emptyList()
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val cols = arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_SIZE)
        val out = mutableListOf<VaultEntry>()
        val s = sealer()
        context.contentResolver.query(children, cols, null, null, null)?.use { c ->
            while (c.moveToNext()) {
                val display = c.getString(1) ?: continue
                if (!display.endsWith(SUFFIX)) continue
                val doc = DocumentsContract.buildDocumentUriUsingTree(tree, c.getString(0))
                val name =
                    try {
                        context.contentResolver.openInputStream(doc)?.use { VaultFormat.readName(it, s) }
                    } catch (_: Exception) {
                        null
                    }
                out += VaultEntry(doc, name, if (c.isNull(2)) 0 else c.getLong(2))
            }
        }
        return out.sortedBy { it.name?.lowercase() ?: "\uffff" }
    }

    /** Encrypts [source] into the vault. The original stays where it was; the owner deletes it there. */
    fun add(source: Uri): String {
        val tree = folder() ?: throw IllegalStateException("Choose a vault folder first.")
        val name = displayName(source)
        val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val target =
            DocumentsContract.createDocument(context.contentResolver, parent, "application/octet-stream", UUID.randomUUID().toString() + SUFFIX)
                ?: throw IllegalStateException("The folder refused a new file.")
        try {
            val input = context.contentResolver.openInputStream(source) ?: throw IllegalStateException("Couldn't read the file.")
            input.use { inp ->
                val out = context.contentResolver.openOutputStream(target, "w") ?: throw IllegalStateException("Couldn't write to the folder.")
                out.use { VaultFormat.write(name, inp, it, sealer()) }
            }
        } catch (e: Exception) {
            runCatching { DocumentsContract.deleteDocument(context.contentResolver, target) }
            throw e
        }
        return VaultFormat.cleanName(name)
    }

    /** Decrypts [entry] into a fresh file in this app's cache (cleared each time) and returns it. */
    fun decryptForViewing(entry: VaultEntry): File {
        val dir = File(context.cacheDir, OPEN_DIR)
        dir.deleteRecursively()
        dir.mkdirs()
        val tmp = File(dir, "opening")
        val name =
            try {
                context.contentResolver.openInputStream(entry.document)?.use { inp ->
                    tmp.outputStream().use { VaultFormat.read(inp, it, sealer()) }
                } ?: throw IllegalStateException("Couldn't read the file.")
            } catch (e: Exception) {
                // Part of a file that failed its check is never shown.
                dir.deleteRecursively()
                throw e
            }
        val shown = File(dir, VaultFormat.cleanName(name))
        if (!tmp.renameTo(shown)) throw IllegalStateException("Couldn't prepare the file.")
        return shown
    }

    /** Removes the decrypted copy left from the last [decryptForViewing]. */
    fun clearViewed() {
        File(context.cacheDir, OPEN_DIR).deleteRecursively()
    }

    fun delete(entry: VaultEntry) {
        DocumentsContract.deleteDocument(context.contentResolver, entry.document)
    }

    fun displayName(uri: Uri): String =
        try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        } catch (_: Exception) {
            null
        } ?: uri.lastPathSegment ?: "file"

    companion object {
        private const val KEY_TREE = "tree"
        const val SUFFIX = ".vlv"

        /** Must match `res/xml/vault_paths.xml`. */
        const val OPEN_DIR = "vault-open"
    }
}
