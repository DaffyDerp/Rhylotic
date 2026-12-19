package com.daffyderp.rhylotic.core.data

import org.json.JSONObject
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Locked notes. One random 256-bit vault key encrypts every locked note (AES-256-GCM).
 * The vault key itself is stored only wrapped: by a key derived from the lock password
 * (PBKDF2-SHA256), and optionally by a biometric-gated Android Keystore key.
 */
object NoteVault {
    const val ITERATIONS = 600_000
    private const val GCM_BITS = 128
    private val random = SecureRandom()
    private val b64 = Base64.getEncoder()
    private val unb64 = Base64.getDecoder()

    /** What's kept on disk: nothing here opens a note without the password or the fingerprint. */
    data class Vault(val salt: ByteArray, val iterations: Int, val byPassword: ByteArray, val byBiometric: ByteArray? = null, val byRecovery: ByteArray? = null) {
        fun toJson(): String = JSONObject().put("v", 1).put("salt", b64.encodeToString(salt)).put("iterations", iterations)
            .put("byPassword", b64.encodeToString(byPassword)).apply {
                byBiometric?.let { put("byBiometric", b64.encodeToString(it)) }
                byRecovery?.let { put("byRecovery", b64.encodeToString(it)) }
            }.toString()
        private fun ByteArray?.same(o: ByteArray?) = if (this == null) o == null else o != null && contentEquals(o)
        override fun equals(other: Any?) = other is Vault && salt.contentEquals(other.salt) && iterations == other.iterations &&
            byPassword.contentEquals(other.byPassword) && byBiometric.same(other.byBiometric) && byRecovery.same(other.byRecovery)
        override fun hashCode() = salt.contentHashCode()
        companion object {
            fun fromJson(s: String?): Vault? = runCatching {
                val o = JSONObject(s ?: return null)
                Vault(unb64.decode(o.getString("salt")), o.getInt("iterations"), unb64.decode(o.getString("byPassword")), o.optString("byBiometric").ifEmpty { null }?.let(unb64::decode),
                    o.optString("byRecovery").ifEmpty { null }?.let(unb64::decode))
            }.getOrNull()
        }
    }

    /** A locked note's contents. */
    data class Locked(val title: String, val body: String, val hideTitle: Boolean)

    fun passwordKey(password: CharArray, salt: ByteArray, iterations: Int = ITERATIONS): SecretKey {
        val spec = PBEKeySpec(password, salt, iterations, 256)
        try { return SecretKeySpec(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded, "AES") } finally { spec.clearPassword() }
    }

    private fun encrypt(key: SecretKey, plain: ByteArray): ByteArray {
        val iv = ByteArray(12).also(random::nextBytes)
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_BITS, iv)) }
        return iv + c.doFinal(plain)
    }

    private fun decrypt(key: SecretKey, data: ByteArray): ByteArray? = try {
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_BITS, data.copyOfRange(0, 12))) }
        c.doFinal(data, 12, data.size - 12)
    } catch (e: AEADBadTagException) { null } catch (e: IllegalArgumentException) { null }

    /** A new vault for [password]; returns it with the open vault key. */
    fun create(password: CharArray, iterations: Int = ITERATIONS): Pair<Vault, SecretKey> {
        val vaultKey = SecretKeySpec(ByteArray(32).also(random::nextBytes), "AES")
        val salt = ByteArray(16).also(random::nextBytes)
        return Vault(salt, iterations, encrypt(passwordKey(password, salt, iterations), vaultKey.encoded)) to vaultKey
    }

    /** The vault key, or null if the password is wrong. */
    fun unlock(v: Vault, password: CharArray): SecretKey? =
        decrypt(passwordKey(password, v.salt, v.iterations), v.byPassword)?.let { SecretKeySpec(it, "AES") }

    /** Re-wraps the same vault key under a new password; locked notes don't change. */
    fun changePassword(v: Vault, key: SecretKey, newPassword: CharArray): Vault {
        val salt = ByteArray(16).also(random::nextBytes)
        return v.copy(salt = salt, byPassword = encrypt(passwordKey(newPassword, salt, v.iterations), key.encoded))
    }

    /**
     * A new recovery key for this vault (replacing any old one, which stops working).
     * Returns the vault with the recovery wrap and the key as text to write down.
     */
    fun withRecoveryKey(v: Vault, key: SecretKey): Pair<Vault, String> {
        val raw = RecoveryKey.random()
        return v.copy(byRecovery = encrypt(SecretKeySpec(raw, "AES"), key.encoded)) to RecoveryKey.encode(raw)
    }

    /** The vault key from a recovery key, or null if it's wrong or the vault has none. */
    fun unlockWithRecovery(v: Vault, text: String): SecretKey? {
        val raw = RecoveryKey.decode(text).takeIf { it.size == RecoveryKey.BYTES } ?: return null
        return decrypt(SecretKeySpec(raw, "AES"), v.byRecovery ?: return null)?.let { SecretKeySpec(it, "AES") }
    }

    /** Wraps the vault key with a cipher the biometric prompt has unlocked (ENCRYPT mode, GCM). */
    fun wrapForBiometric(v: Vault, key: SecretKey, cipher: Cipher): Vault = v.copy(byBiometric = cipher.iv + cipher.doFinal(key.encoded))

    /** IV the biometric DECRYPT cipher must be initialised with. */
    fun biometricIv(v: Vault): ByteArray? = v.byBiometric?.copyOfRange(0, 12)

    fun unwrapWithBiometric(v: Vault, cipher: Cipher): SecretKey? = v.byBiometric?.let { w ->
        runCatching { SecretKeySpec(cipher.doFinal(w, 12, w.size - 12), "AES") }.getOrNull()
    }

    fun seal(key: SecretKey, c: Locked): String {
        val json = JSONObject().put("title", c.title).put("body", c.body).put("hideTitle", c.hideTitle).toString()
        return "rv1:" + b64.encodeToString(encrypt(key, json.toByteArray(Charsets.UTF_8)))
    }

    fun open(key: SecretKey, payload: String): Locked? {
        if (!payload.startsWith("rv1:")) return null
        val plain = decrypt(key, runCatching { unb64.decode(payload.removePrefix("rv1:")) }.getOrNull() ?: return null) ?: return null
        val o = JSONObject(String(plain, Charsets.UTF_8))
        return Locked(o.optString("title"), o.optString("body"), o.optBoolean("hideTitle"))
    }
}
