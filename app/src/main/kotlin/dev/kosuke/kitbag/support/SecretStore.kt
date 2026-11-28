package dev.kosuke.kitbag.support

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.core.content.edit
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.security.SecureRandom
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Storage abstraction for sensitive strings such as private calendar subscription URLs.
 */
interface SecretStore {
    fun get(key: String): String?
    fun set(key: String, value: String)
    fun delete(key: String)
}

/**
 * Thrown when secure key storage cannot encrypt or persist a secret.
 */
class SecretStoreUnavailableException(
    message: String,
    cause: Throwable? = null,
) : RuntimeException(message, cause)

/**
 * Thread-safe in-memory [SecretStore] for JVM unit tests and Compose previews.
 */
class InMemorySecretStore : SecretStore {
    private val map = ConcurrentHashMap<String, String>()

    override fun get(key: String): String? = map[key]

    override fun set(key: String, value: String) {
        map[key] = value
    }

    override fun delete(key: String) {
        map.remove(key)
    }
}

/**
 * AES-256-GCM codec encoding `iv (12 bytes) || ciphertext` as Base64 and returning `null`
 * safely on tampered or malformed payloads.
 */
object AesGcmCodec {
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    const val IV_LENGTH_BYTES: Int = 12
    const val TAG_LENGTH_BITS: Int = 128
    private const val TAG_LENGTH_BYTES: Int = TAG_LENGTH_BITS / 8

    private val secureRandom = SecureRandom()

    fun encrypt(plaintext: String, key: SecretKey): String {
        val iv = ByteArray(IV_LENGTH_BYTES)
        secureRandom.nextBytes(iv)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(TAG_LENGTH_BITS, iv))
        val ciphertext = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        return encode(iv, ciphertext)
    }

    fun encode(iv: ByteArray, ciphertext: ByteArray): String {
        val combined = ByteArray(iv.size + ciphertext.size)
        System.arraycopy(iv, 0, combined, 0, iv.size)
        System.arraycopy(ciphertext, 0, combined, iv.size, ciphertext.size)
        return Base64.getEncoder().encodeToString(combined)
    }

    fun decrypt(encoded: String, key: SecretKey): String? {
        val combined = try {
            Base64.getDecoder().decode(encoded)
        } catch (_: IllegalArgumentException) {
            return null
        }
        if (combined.size < IV_LENGTH_BYTES + TAG_LENGTH_BYTES) {
            return null
        }
        val iv = combined.copyOfRange(0, IV_LENGTH_BYTES)
        val ciphertext = combined.copyOfRange(IV_LENGTH_BYTES, combined.size)
        return try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_LENGTH_BITS, iv))
            val plaintext = cipher.doFinal(ciphertext)
            String(plaintext, Charsets.UTF_8)
        } catch (_: GeneralSecurityException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
    }
}

/**
 * Android Keystore-backed [SecretStore] storing only AES-256-GCM Base64 ciphertext in
 * backup-excluded [SharedPreferences] (`kitbag_secret_urls`).
 */
class AndroidKeystoreSecretStore(
    context: Context,
) : SecretStore {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    @Synchronized
    override fun get(key: String): String? {
        val encoded = prefs.getString(key, null) ?: return null
        val secretKey = loadExistingKey() ?: return null
        return AesGcmCodec.decrypt(encoded, secretKey)
    }

    @Synchronized
    override fun set(key: String, value: String) {
        try {
            val secretKey = getOrCreateKey()
            // AndroidKeyStore requires keystore-generated IVs when randomized encryption is enabled.
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, secretKey)
            val iv = cipher.iv
            if (iv == null || iv.size != AesGcmCodec.IV_LENGTH_BYTES) {
                throw SecretStoreUnavailableException("Unexpected AES-GCM IV length from AndroidKeyStore")
            }
            val ciphertext = cipher.doFinal(value.toByteArray(Charsets.UTF_8))
            val encoded = AesGcmCodec.encode(iv, ciphertext)
            val committed = prefs.edit().putString(key, encoded).commit()
            if (!committed) {
                throw SecretStoreUnavailableException("Failed to commit encrypted secret")
            }
        } catch (e: SecretStoreUnavailableException) {
            throw e
        } catch (e: GeneralSecurityException) {
            throw SecretStoreUnavailableException("AndroidKeyStore encryption failed", e)
        } catch (e: RuntimeException) {
            throw SecretStoreUnavailableException("Secret storage unavailable", e)
        }
    }

    @Synchronized
    override fun delete(key: String) {
        prefs.edit { remove(key) }
    }

    private fun loadExistingKey(): SecretKey? = try {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.secretKey
    } catch (_: GeneralSecurityException) {
        null
    } catch (_: Exception) {
        null
    }

    private fun getOrCreateKey(): SecretKey {
        loadExistingKey()?.let { return it }
        val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build()
        keyGen.init(spec)
        return keyGen.generateKey()
    }

    companion object {
        const val PREFS_NAME = "kitbag_secret_urls"
        const val KEY_ALIAS = "dev.kosuke.kitbag.subscriptions.aesgcm"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    }
}
