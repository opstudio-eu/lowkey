package com.rheerkens.androidkeyboard.ai

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** The secrets the AI actions use; each is stored on its own. */
enum class Secret(val key: String) {
    OPENAI_API_KEY("openai_api_key"),
    SERVER_TOKEN("ai_server_token"),
}

/** Public state is just metadata. A missing binding belongs to an older, unverified token. */
internal data class SecretState(
    val saved: Boolean = false,
    val refused: Boolean = false,
    val serverId: String? = null,
    val version: Int = 0,
) {
    fun needsReview(serverBase: String?): Boolean =
        saved && (serverBase == null || serverId != serverBinding(serverBase))

    fun read(secret: Secret, base: String, expectedVersion: Int, decrypt: () -> String?): Credential {
        if (version != expectedVersion) return Credential(null, AiSetupProblem.SETTINGS_CHANGED)
        if (!saved) return Credential(null)
        if (secret == Secret.SERVER_TOKEN && needsReview(base)) return Credential(null, AiSetupProblem.CHECK_TOKEN)
        val value = decrypt() ?: return Credential(null, AiSetupProblem.CREDENTIAL_UNAVAILABLE)
        return Credential(value)
    }
}

// Use the canonical API base, including its path. Keep no additional copy of the user's address.
internal fun serverBinding(base: String): String =
    java.util.Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-256").digest(base.toByteArray()))

/** No data class / toString exposing plaintext credentials. */
internal class Credential(val value: String?, val problem: AiSetupProblem? = null)

/** Encrypted separately from settings. Only the IO dispatcher touches the keystore. */
class SecretStore(context: Context) {
    private val prefs = context.getSharedPreferences("secrets", Context.MODE_PRIVATE)
    private fun refusedKey(secret: Secret) = secret.key + "_refused"
    private val _state = MutableStateFlow(Secret.entries.associateWith { secret ->
        SecretState(
            saved = prefs.contains(secret.key),
            refused = prefs.contains(secret.key) && prefs.getBoolean(refusedKey(secret), false),
            serverId = if (secret == Secret.SERVER_TOKEN) prefs.getString(SERVER_BINDING, null) else null,
        )
    })
    internal val state: StateFlow<Map<Secret, SecretState>> = _state.asStateFlow()

    init {
        // Old suffix hints could contain the whole value for short tokens.
        if (Secret.entries.any { prefs.contains(it.key + "_hint") }) {
            prefs.edit { Secret.entries.forEach { remove(it.key + "_hint") } }
        }
    }

    private fun publish(secret: Secret, value: SecretState) {
        _state.value = _state.value + (secret to value)
    }

    /** Ignore a late 401 after replacement. An anonymous request cannot invalidate a token. */
    @Synchronized
    internal fun markRefused(secret: Secret, version: Int) {
        val current = state.value.getValue(secret)
        if (current.version != version || !current.saved) return
        prefs.edit { putBoolean(refusedKey(secret), true) }
        publish(secret, current.copy(refused = true))
    }

    @Synchronized
    internal fun read(secret: Secret, base: String, expectedVersion: Int): Credential =
        state.value.getValue(secret).read(secret, base, expectedVersion) {
            decrypt(secret, base)
        }

    private fun decrypt(secret: Secret, base: String): String? {
        val stored = prefs.getString(secret.key, null) ?: return null
        return try {
            val bytes = Base64.decode(stored, Base64.NO_WRAP)
            if (bytes.size <= IV_BYTES) return null
            val cipher = Cipher.getInstance(TRANSFORMATION)
            val savedKey = key(create = false) ?: return null
            cipher.init(Cipher.DECRYPT_MODE, savedKey, GCMParameterSpec(128, bytes, 0, IV_BYTES))
            if (secret == Secret.SERVER_TOKEN) cipher.updateAAD(base.toByteArray())
            String(cipher.doFinal(bytes, IV_BYTES, bytes.size - IV_BYTES), Charsets.UTF_8)
        } catch (_: GeneralSecurityException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        } catch (_: java.security.ProviderException) {
            null
        } catch (_: java.io.IOException) {
            null
        }
    }

    /** A transient keystore error must never reset the key or delete a different secret. */
    @Synchronized
    internal fun set(secret: Secret, value: String?, serverBase: String?, expectedVersion: Int): Boolean {
        val current = state.value.getValue(secret)
        if (current.version != expectedVersion) return false
        val text = value?.trim().orEmpty()
        val base = if (secret == Secret.SERVER_TOKEN && text.isNotEmpty()) serverBase ?: return false else null
        val encoded = if (text.isEmpty()) null else {
            val sealed = seal(text, base) ?: return false
            Base64.encodeToString(sealed, Base64.NO_WRAP)
        }
        val serverId = base?.let(::serverBinding)
        val previous = prefs.getString(secret.key, null)
        fun persist(ciphertext: String?, id: String?, refused: Boolean): Boolean {
            val editor = prefs.edit().putString(secret.key, ciphertext).putBoolean(refusedKey(secret), refused)
            if (secret == Secret.SERVER_TOKEN) editor.putString(SERVER_BINDING, id)
            return editor.commit()
        }
        if (!persist(encoded, serverId, false)) {
            // SharedPreferences also updates its in-memory map on a failed disk write.
            persist(previous, current.serverId, current.refused)
            return false
        }
        publish(secret, SecretState(saved = encoded != null, serverId = serverId, version = current.version + 1))
        return true
    }

    private fun seal(text: String, base: String?): ByteArray? = try {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        val encryptionKey = key(create = true) ?: throw GeneralSecurityException()
        cipher.init(Cipher.ENCRYPT_MODE, encryptionKey)
        if (base != null) cipher.updateAAD(base.toByteArray())
        cipher.iv + cipher.doFinal(text.toByteArray(Charsets.UTF_8))
    } catch (_: GeneralSecurityException) {
        null
    } catch (_: java.security.ProviderException) {
        null
    } catch (_: java.io.IOException) {
        null
    }

    private fun key(create: Boolean): SecretKey? {
        val store = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        (store.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        if (!create) return null
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE).apply {
            init(
                KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build(),
            )
        }.generateKey()
    }

    private companion object {
        const val SERVER_BINDING = "server_binding"
        const val KEYSTORE = "AndroidKeyStore"
        const val ALIAS = "lowkey-secrets"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_BYTES = 12
    }
}
