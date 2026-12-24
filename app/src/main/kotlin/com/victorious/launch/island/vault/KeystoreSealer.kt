package com.victorious.launch.island.vault

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.victorious.launch.core.vault.VaultSealer
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * The Island vault key: AES-256-GCM in Android Keystore, made inside Island by Island's copy of VictorLaunch. Erasing
 * Island erases its keystore, so every vault file on the SD card becomes unreadable. The key never leaves Keystore.
 */
class KeystoreSealer : VaultSealer {
    private val key: SecretKey = loadOrCreate()

    override fun seal(plain: ByteArray, aad: ByteArray): Pair<ByteArray, ByteArray> {
        val c = Cipher.getInstance(TRANSFORM)
        c.init(Cipher.ENCRYPT_MODE, key)
        c.updateAAD(aad)
        val sealed = c.doFinal(plain)
        return c.iv to sealed
    }

    override fun open(iv: ByteArray, sealed: ByteArray, aad: ByteArray): ByteArray {
        val c = Cipher.getInstance(TRANSFORM)
        c.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
        c.updateAAD(aad)
        return c.doFinal(sealed)
    }

    companion object {
        private const val ALIAS = "island_vault_v1"
        private const val TRANSFORM = "AES/GCM/NoPadding"

        private fun loadOrCreate(): SecretKey {
            val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
            val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
            gen.init(
                KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build(),
            )
            return gen.generateKey()
        }
    }
}
