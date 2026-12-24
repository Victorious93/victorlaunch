package com.victorious.launch.core.vault

import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.EOFException
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer

/**
 * Seals and opens one record with AES-GCM. On the phone the key lives in Island's Android Keystore, so erasing Island
 * erases the key and every vault file becomes unreadable; tests use a software key.
 */
interface VaultSealer {
    /** Returns the 12-byte IV and the ciphertext with its tag. */
    fun seal(plain: ByteArray, aad: ByteArray): Pair<ByteArray, ByteArray>

    /** Throws when the tag doesn't match (wrong key, changed bytes, or a record moved). */
    fun open(iv: ByteArray, sealed: ByteArray, aad: ByteArray): ByteArray
}

class VaultFormatException(message: String) : Exception(message)

/**
 * The Island vault file (Victorious, 24 Dec 2026: Island files saved to the SD card, encrypted with a key that the Island
 * wipe destroys). Layout: `VLV1`, then a sealed name record, then sealed chunks of at most [CHUNK] bytes. Each record is
 * `u32 length`, `12-byte IV`, ciphertext. The name's AAD is `name`; a chunk's AAD is `c`, its index and a final flag, so
 * chunks can't be dropped, reordered or cut off without [read] failing. Chunks keep memory small for large files.
 */
object VaultFormat {
    private val MAGIC = byteArrayOf('V'.code.toByte(), 'L'.code.toByte(), 'V'.code.toByte(), '1'.code.toByte())
    const val CHUNK = 1 shl 20
    const val MAX_NAME_BYTES = 255
    private const val IV_LEN = 12
    private const val TAG_LEN = 16
    private val NAME_AAD = "name".toByteArray(Charsets.US_ASCII)

    /** Encrypts [input] as a vault file named [name] into [out]. Returns the number of plain bytes. */
    fun write(name: String, input: InputStream, out: OutputStream, sealer: VaultSealer): Long {
        val nameBytes = cleanName(name).toByteArray(Charsets.UTF_8)
        out.write(MAGIC)
        writeRecord(out, sealer.seal(nameBytes, NAME_AAD))
        var cur = ByteArray(CHUNK)
        var next = ByteArray(CHUNK)
        var curLen = readFully(input, cur)
        var index = 0L
        var total = 0L
        while (true) {
            // A full chunk may be followed by more; anything shorter is the end.
            val nextLen = if (curLen == CHUNK) readFully(input, next) else 0
            val final = nextLen == 0
            writeRecord(out, sealer.seal(cur.copyOf(curLen), chunkAad(index, final)))
            total += curLen
            index++
            if (final) break
            val t = cur
            cur = next
            next = t
            curLen = nextLen
        }
        out.flush()
        return total
    }

    /** The file's name, reading only the start of [input]. */
    fun readName(input: InputStream, sealer: VaultSealer): String {
        val data = DataInputStream(input)
        checkMagic(data)
        return openRecord(data, sealer, NAME_AAD, MAX_NAME_BYTES + TAG_LEN).toString(Charsets.UTF_8)
    }

    /** Decrypts the whole file into [out] and returns its name. Nothing is trusted until the final chunk checks out. */
    fun read(input: InputStream, out: OutputStream, sealer: VaultSealer): String {
        val data = DataInputStream(input)
        checkMagic(data)
        val name = openRecord(data, sealer, NAME_AAD, MAX_NAME_BYTES + TAG_LEN).toString(Charsets.UTF_8)
        var index = 0L
        while (true) {
            val (iv, sealed) = readRecord(data, CHUNK + TAG_LEN) ?: throw VaultFormatException("the file ends before its last part")
            val plain =
                try {
                    sealer.open(iv, sealed, chunkAad(index, false))
                } catch (_: Exception) {
                    val last =
                        try {
                            sealer.open(iv, sealed, chunkAad(index, true))
                        } catch (_: Exception) {
                            throw VaultFormatException("part ${index + 1} doesn't match the key")
                        }
                    out.write(last)
                    if (data.read() != -1) throw VaultFormatException("extra bytes after the last part")
                    out.flush()
                    return name
                }
            out.write(plain)
            index++
        }
    }

    /** A name safe to show and to use for a temporary file: no folders, no control characters, at most 255 bytes. */
    fun cleanName(name: String): String {
        var n = name.substringAfterLast('/').substringAfterLast('\\').filter { it >= ' ' && it != '\u007f' }.trim()
        if (n.isEmpty() || n == "." || n == "..") n = "file"
        while (n.toByteArray(Charsets.UTF_8).size > MAX_NAME_BYTES) n = n.dropLast(1)
        return n
    }

    private fun chunkAad(index: Long, final: Boolean): ByteArray =
        ByteBuffer.allocate(10).put('c'.code.toByte()).putLong(index).put(if (final) 1 else 0).array()

    private fun writeRecord(out: OutputStream, record: Pair<ByteArray, ByteArray>) {
        val (iv, sealed) = record
        require(iv.size == IV_LEN) { "IV must be $IV_LEN bytes" }
        out.write(ByteBuffer.allocate(4).putInt(sealed.size).array())
        out.write(iv)
        out.write(sealed)
    }

    private fun readRecord(data: DataInputStream, max: Int): Pair<ByteArray, ByteArray>? {
        val len =
            try {
                data.readInt()
            } catch (_: EOFException) {
                return null
            }
        if (len < TAG_LEN || len > max) throw VaultFormatException("a part has an impossible size")
        val iv = ByteArray(IV_LEN).also { data.readFully(it) }
        val sealed = ByteArray(len).also { data.readFully(it) }
        return iv to sealed
    }

    private fun openRecord(data: DataInputStream, sealer: VaultSealer, aad: ByteArray, max: Int): ByteArray {
        val (iv, sealed) = readRecord(data, max) ?: throw VaultFormatException("the file has no name")
        return try {
            sealer.open(iv, sealed, aad)
        } catch (_: Exception) {
            throw VaultFormatException("this file doesn't match Island's key")
        }
    }

    private fun checkMagic(data: DataInputStream) {
        val head = ByteArray(4)
        try {
            data.readFully(head)
        } catch (_: EOFException) {
            throw VaultFormatException("not an Island vault file")
        }
        if (!head.contentEquals(MAGIC)) throw VaultFormatException("not an Island vault file")
    }

    private fun readFully(input: InputStream, buf: ByteArray): Int {
        var n = 0
        while (n < buf.size) {
            val r = input.read(buf, n, buf.size - n)
            if (r < 0) break
            n += r
        }
        return n
    }

    /** For tests and size checks: the bytes [write] produces for [plain]. */
    fun sealToBytes(name: String, plain: ByteArray, sealer: VaultSealer): ByteArray =
        ByteArrayOutputStream().also { write(name, plain.inputStream(), it, sealer) }.toByteArray()
}
