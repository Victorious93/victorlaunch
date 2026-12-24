package com.victorious.launch.core

import com.victorious.launch.core.vault.VaultFormat
import com.victorious.launch.core.vault.VaultFormatException
import com.victorious.launch.core.vault.VaultSealer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** A software stand-in for Island's Keystore key. */
private class SoftSealer(private val key: SecretKey = newKey()) : VaultSealer {
    override fun seal(plain: ByteArray, aad: ByteArray): Pair<ByteArray, ByteArray> {
        val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
        c.updateAAD(aad)
        return iv to c.doFinal(plain)
    }

    override fun open(iv: ByteArray, sealed: ByteArray, aad: ByteArray): ByteArray {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
        c.updateAAD(aad)
        return c.doFinal(sealed)
    }

    companion object {
        fun newKey(): SecretKey = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
    }
}

class VaultFormatTest {
    private val sealer = SoftSealer()

    private fun roundTrip(plain: ByteArray, name: String = "photo.jpg"): Pair<String, ByteArray> {
        val file = VaultFormat.sealToBytes(name, plain, sealer)
        val out = ByteArrayOutputStream()
        val got = VaultFormat.read(file.inputStream(), out, sealer)
        return got to out.toByteArray()
    }

    @Test
    fun emptySmallExactAndMultiChunkFilesComeBackUnchanged() {
        val rnd = java.util.Random(7)
        for (size in listOf(0, 1, 1000, VaultFormat.CHUNK - 1, VaultFormat.CHUNK, VaultFormat.CHUNK + 1, 2 * VaultFormat.CHUNK + 17)) {
            val plain = ByteArray(size).also { rnd.nextBytes(it) }
            val (name, back) = roundTrip(plain)
            assertEquals("photo.jpg", name)
            assertArrayEquals("size $size", plain, back)
        }
    }

    @Test
    fun theNameAndContentAreNotInTheFile() {
        val plain = "my secret note".toByteArray()
        val file = VaultFormat.sealToBytes("taxes-2026.txt", plain, sealer)
        val text = String(file, Charsets.ISO_8859_1)
        assertFalse(text.contains("taxes"))
        assertFalse(text.contains("secret"))
        assertEquals("taxes-2026.txt", VaultFormat.readName(file.inputStream(), sealer))
    }

    @Test
    fun anotherKeyReadsNothing() {
        val file = VaultFormat.sealToBytes("a.txt", "hello".toByteArray(), sealer)
        expectFailure { VaultFormat.read(file.inputStream(), ByteArrayOutputStream(), SoftSealer()) }
        expectFailure { VaultFormat.readName(file.inputStream(), SoftSealer()) }
    }

    @Test
    fun changedCutOrExtendedFilesAreRefused() {
        val plain = ByteArray(VaultFormat.CHUNK + 500) { it.toByte() }
        val file = VaultFormat.sealToBytes("a.bin", plain, sealer)
        // A flipped byte in the last part.
        expectFailure { VaultFormat.read(file.copyOf().also { it[it.size - 3] = (it[it.size - 3] + 1).toByte() }.inputStream(), ByteArrayOutputStream(), sealer) }
        // The last part removed: the first part isn't marked final.
        val firstPartEnd = 4 + (4 + 12 + "a.bin".length + 16) + (4 + 12 + VaultFormat.CHUNK + 16)
        expectFailure { VaultFormat.read(file.copyOf(firstPartEnd).inputStream(), ByteArrayOutputStream(), sealer) }
        // Bytes added after the last part.
        expectFailure { VaultFormat.read((file + byteArrayOf(1, 2, 3)).inputStream(), ByteArrayOutputStream(), sealer) }
        // Not a vault file at all.
        expectFailure { VaultFormat.read("hello".toByteArray().inputStream(), ByteArrayOutputStream(), sealer) }
    }

    @Test
    fun namesLoseFoldersAndControlCharacters() {
        assertEquals("passwd", VaultFormat.cleanName("../../etc/passwd"))
        assertEquals("a.txt", VaultFormat.cleanName("C:\\\\Users\\\\a.txt"))
        assertEquals("ab.txt", VaultFormat.cleanName("a\u0000b.txt"))
        assertEquals("file", VaultFormat.cleanName(".."))
        assertTrue(VaultFormat.cleanName("é".repeat(300)).toByteArray().size <= VaultFormat.MAX_NAME_BYTES)
    }

    private fun expectFailure(block: () -> Unit) {
        try {
            block()
            fail("expected the vault to refuse this file")
        } catch (_: VaultFormatException) {
        }
    }
}
