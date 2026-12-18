package com.daffyderp.rhylotic.core.data.backup

import org.json.JSONObject
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Password protection for backups:
 * one JSON header line, then AES-256-GCM ciphertext (tag appended), with the
 * key from PBKDF2-HMAC-SHA256. The same shape as Libraries 2's sealed backups,
 * under Rhylotic's own format name.
 */
object Sealing {
    const val FORMAT = "rhylotic-sealed"

    /** OWASP's 2023 recommendation for PBKDF2-HMAC-SHA256; about half a second on a mid-range phone. */
    const val ITERATIONS = 600_000

    fun isSealed(bytes: ByteArray): Boolean =
        bytes.size > 30 && String(bytes, 0, minOf(bytes.size, 40), Charsets.UTF_8).startsWith("{\"format\":\"$FORMAT\"")

    fun seal(plain: ByteArray, password: CharArray, iterations: Int = ITERATIONS): ByteArray {
        val rnd = SecureRandom()
        val salt = ByteArray(16).also(rnd::nextBytes)
        val iv = ByteArray(12).also(rnd::nextBytes)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key(password, salt, iterations), GCMParameterSpec(128, iv))
        val header = JSONObject().apply {
            put("format", FORMAT); put("v", 1)
            put("salt", b64(salt)); put("iv", b64(iv)); put("iter", iterations)
        }.toString() + "\n"
        return header.toByteArray(Charsets.UTF_8) + cipher.doFinal(plain)
    }

    /** @throws BackupException on a wrong password or a damaged file. */
    fun unseal(sealed: ByteArray, password: CharArray): ByteArray {
        val nl = sealed.indexOf('\n'.code.toByte())
        if (nl < 0) throw BackupException("The backup file is damaged.")
        val h = JSONObject(String(sealed, 0, nl, Charsets.UTF_8))
        if (h.optString("format") != FORMAT) throw BackupException("That isn't a password-protected Rhylotic backup.")
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(
            Cipher.DECRYPT_MODE,
            key(password, unb64(h.getString("salt")), h.optInt("iter", ITERATIONS)),
            GCMParameterSpec(128, unb64(h.getString("iv"))),
        )
        return try {
            cipher.doFinal(sealed, nl + 1, sealed.size - nl - 1)
        } catch (e: AEADBadTagException) {
            throw BackupException("That password doesn't open this backup.")
        }
    }

    private fun key(password: CharArray, salt: ByteArray, iterations: Int): SecretKeySpec {
        val spec = PBEKeySpec(password, salt, iterations, 256)
        val bytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        spec.clearPassword()
        return SecretKeySpec(bytes, "AES")
    }

    private fun b64(b: ByteArray) = Base64.getEncoder().encodeToString(b)
    private fun unb64(s: String) = Base64.getDecoder().decode(s)
}
