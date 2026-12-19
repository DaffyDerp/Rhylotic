package com.daffyderp.rhylotic.core.data

import java.security.SecureRandom

/**
 * Recovery keys, written the way Libraries 2 printed them: base32 over an alphabet with no
 * look-alike letters (no I, L, O, U), in groups of four. Reading forgives O for 0 and I or L
 * for 1, case, spaces and dashes, so a key copied by hand still works.
 */
object RecoveryKey {
    const val ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"
    /** 256 bits: as strong as the vault key it wraps, so no key stretching is needed. */
    const val BYTES = 32

    fun random(): ByteArray = ByteArray(BYTES).also(SecureRandom()::nextBytes)

    fun encode(bytes: ByteArray): String {
        val sb = StringBuilder()
        var acc = 0; var bits = 0
        for (b in bytes) {
            acc = (acc shl 8) or (b.toInt() and 255); bits += 8
            while (bits >= 5) { sb.append(ALPHABET[(acc ushr (bits - 5)) and 31]); bits -= 5 }
            acc = acc and ((1 shl bits) - 1)
        }
        if (bits > 0) sb.append(ALPHABET[(acc shl (5 - bits)) and 31])
        return sb.chunked(4).joinToString("-")
    }

    fun decode(text: String): ByteArray {
        val t = text.uppercase().replace('O', '0').replace('I', '1').replace('L', '1')
        var bits = 0; var acc = 0
        val out = java.io.ByteArrayOutputStream()
        for (ch in t) {
            val v = ALPHABET.indexOf(ch); if (v < 0) continue
            acc = ((acc shl 5) or v) and 0xFFFF; bits += 5
            if (bits >= 8) { out.write((acc ushr (bits - 8)) and 255); bits -= 8 }
        }
        return out.toByteArray()
    }
}
