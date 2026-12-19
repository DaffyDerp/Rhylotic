package com.daffyderp.rhylotic.core.data.importer

import org.bouncycastle.crypto.generators.Argon2BytesGenerator
import org.bouncycastle.crypto.params.Argon2Parameters
import org.json.JSONObject
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Opens Libraries 2 locked notes, exactly as its app.js did (eb/iJ/O_ and Bl): the PIN (or
 * recovery key) unwraps the vault key from `meta.vault`, which then opens each `lock.payload`.
 */
object Libraries2Vault {
    data class Unlocked(val title: String, val body: String, val props: Map<String, Any?>, val tags: List<String>)

    private val b64 = Base64.getDecoder()
    private const val ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"

    private fun gcmOpen(key: ByteArray, iv: ByteArray, data: ByteArray): ByteArray? = runCatching {
        Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv)) }.doFinal(data)
    }.getOrNull()

    private fun pbkdf2(pin: String, salt: ByteArray, iterations: Int): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, iterations, 256)
        try { return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded } finally { spec.clearPassword() }
    }

    private fun argon2id(pin: String, salt: ByteArray, memoryKiB: Int, iterations: Int, parallelism: Int): ByteArray {
        val gen = Argon2BytesGenerator()
        gen.init(Argon2Parameters.Builder(Argon2Parameters.ARGON2_id).withVersion(Argon2Parameters.ARGON2_VERSION_13)
            .withSalt(salt).withMemoryAsKB(memoryKiB).withIterations(iterations).withParallelism(parallelism).build())
        return ByteArray(32).also { gen.generateBytes(pin.toByteArray(Charsets.UTF_8), it) }
    }

    /** The key that wraps the vault key, from the PIN and the vault's key-stretching settings. */
    internal fun pinKey(vault: JSONObject, pin: String): ByteArray {
        val kdf = vault.optJSONObject("kdf") ?: return pbkdf2(pin, b64.decode(vault.getString("salt")), vault.optInt("iter", 150_000).takeIf { it > 0 } ?: 150_000)
        val p = kdf.optJSONObject("params") ?: kdf
        val salt = b64.decode(kdf.getString("salt"))
        return when (kdf.optString("algorithm")) {
            "argon2id" -> argon2id(pin, salt, p.optInt("memory", 65536), p.optInt("iterations", 3), p.optInt("parallelism", 1))
            "pbkdf2-sha256" -> pbkdf2(pin, salt, p.optInt("iterations", 600_000))
            else -> throw IllegalArgumentException("Unknown key-stretching method: " + kdf.optString("algorithm"))
        }
    }

    /** The vault key, or null when the PIN is wrong. */
    fun unlockWithPin(vaultJson: String, pin: String): ByteArray? {
        val v = JSONObject(vaultJson)
        return gcmOpen(pinKey(v, pin), b64.decode(v.getString("iv")), b64.decode(v.getString("wrapped")))?.takeIf { it.size == 32 }
    }

    /** The recovery key as Libraries 2 printed it (groups of four, letters and digits). */
    fun recoveryBytes(text: String): ByteArray {
        val t = text.uppercase().replace(Regex("[^0-9A-Z]"), "").replace('O', '0').replace('I', '1').replace('L', '1')
        var bits = 0; var acc = 0
        val out = mutableListOf<Byte>()
        for (ch in t) {
            val v = ALPHABET.indexOf(ch); if (v < 0) continue
            acc = (acc shl 5) or v; bits += 5
            if (bits >= 8) { out += ((acc ushr (bits - 8)) and 255).toByte(); bits -= 8 }
        }
        return out.toByteArray()
    }

    fun unlockWithRecovery(vaultJson: String, recoveryText: String): ByteArray? {
        val r = JSONObject(vaultJson).optJSONObject("recovery") ?: return null
        val raw = recoveryBytes(recoveryText).takeIf { it.size == 32 } ?: return null
        return gcmOpen(raw, b64.decode(r.getString("iv")), b64.decode(r.getString("wrapped")))?.takeIf { it.size == 32 }
    }

    /** One locked note's contents, or null if it doesn't open with this key. */
    fun open(vaultKey: ByteArray, payloadJson: String): Unlocked? {
        val p = runCatching { JSONObject(payloadJson) }.getOrNull() ?: return null
        val plain = gcmOpen(vaultKey, b64.decode(p.optString("iv")), b64.decode(p.optString("data"))) ?: return null
        val o = JSONObject(String(plain, Charsets.UTF_8))
        val props = o.optJSONObject("props")?.let { pr -> pr.keys().asSequence().associateWith { k -> pr.opt(k) } }.orEmpty()
        val tags = o.optJSONArray("noteTags")?.let { a -> (0 until a.length()).map { a.optString(it) } }.orEmpty().filter { it.isNotBlank() }
        return Unlocked(o.optString("title"), o.optString("body"), props, tags)
    }
}
