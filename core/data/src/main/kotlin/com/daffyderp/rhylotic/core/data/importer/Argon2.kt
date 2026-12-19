package com.daffyderp.rhylotic.core.data.importer

/**
 * Argon2 (RFC 9106, version 1.3) with its own BLAKE2b (RFC 7693), in plain Kotlin.
 *
 * Only used to open Libraries 2 locked notes (Argon2id), so the app doesn't have to ship a whole
 * crypto library for one function. Memory is one LongArray of 128-word blocks; the inner loops
 * allocate nothing. Checked against the RFC 9106 test vectors in Argon2Test.
 */
internal object Argon2 {
    const val TYPE_D = 0
    const val TYPE_I = 1
    const val TYPE_ID = 2
    private const val VERSION = 0x13
    private const val SYNC_POINTS = 4
    private const val WORDS = 128 // 64-bit words in a 1 KiB block

    /**
     * The tag for [password] and [salt]. [memoryKiB] is the memory cost in 1 KiB blocks,
     * [iterations] the number of passes, [parallelism] the number of lanes.
     */
    fun hash(
        type: Int, password: ByteArray, salt: ByteArray, memoryKiB: Int, iterations: Int, parallelism: Int,
        tagLength: Int = 32, secret: ByteArray = ByteArray(0), associated: ByteArray = ByteArray(0),
    ): ByteArray {
        require(type in TYPE_D..TYPE_ID) { "Unknown Argon2 type $type" }
        require(parallelism in 1..0xFFFFFF) { "Parallelism must be 1 to 2^24-1" }
        require(iterations >= 1) { "Iterations must be at least 1" }
        require(memoryKiB >= 8 * parallelism) { "Memory must be at least 8 KiB per lane" }
        require(tagLength >= 4) { "Tag must be at least 4 bytes" }
        require(salt.size >= 8) { "Salt must be at least 8 bytes" }

        val h0 = Blake2b(64).apply {
            int(parallelism); int(tagLength); int(memoryKiB); int(iterations); int(VERSION); int(type)
            int(password.size); update(password); int(salt.size); update(salt)
            int(secret.size); update(secret); int(associated.size); update(associated)
        }.digest()

        val segmentLength = memoryKiB / (SYNC_POINTS * parallelism)
        val laneLength = segmentLength * SYNC_POINTS
        val blockCount = laneLength * parallelism
        val memory = LongArray(blockCount * WORDS)

        // The first two blocks of every lane come straight from H0.
        val seed = ByteArray(72)
        h0.copyInto(seed)
        val blockBytes = ByteArray(1024)
        for (lane in 0 until parallelism) {
            for (i in 0..1) {
                le32(seed, 64, i); le32(seed, 68, lane)
                hPrime(1024, seed, blockBytes)
                val base = (lane * laneLength + i) * WORDS
                for (w in 0 until WORDS) memory[base + w] = le64(blockBytes, w * 8)
            }
        }

        val filler = Filler(memory, type, laneLength, segmentLength, parallelism, blockCount, iterations)
        for (pass in 0 until iterations) for (slice in 0 until SYNC_POINTS) for (lane in 0 until parallelism) filler.segment(pass, slice, lane)

        // XOR the last block of every lane, then stretch it to the tag.
        val last = (laneLength - 1) * WORDS
        val c = memory.copyOfRange(last, last + WORDS)
        for (lane in 1 until parallelism) {
            val base = (lane * laneLength + laneLength - 1) * WORDS
            for (w in 0 until WORDS) c[w] = c[w] xor memory[base + w]
        }
        for (w in 0 until WORDS) put64(blockBytes, w * 8, c[w])
        memory.fill(0)
        return ByteArray(tagLength).also { hPrime(tagLength, blockBytes, it) }
    }

    /** RFC 9106 3.3: H' — BLAKE2b stretched to any output length. */
    private fun hPrime(outLength: Int, input: ByteArray, out: ByteArray) {
        val len = ByteArray(4).also { le32(it, 0, outLength) }
        if (outLength <= 64) {
            Blake2b(outLength).apply { update(len); update(input) }.digest().copyInto(out)
            return
        }
        val r = (outLength + 31) / 32 - 2
        var v = Blake2b(64).apply { update(len); update(input) }.digest()
        v.copyInto(out, 0, 0, 32)
        for (i in 1 until r) {
            v = Blake2b(64).apply { update(v) }.digest()
            v.copyInto(out, i * 32, 0, 32)
        }
        val tail = outLength - 32 * r
        Blake2b(tail).apply { update(v) }.digest().copyInto(out, r * 32)
    }

    private class Filler(
        val memory: LongArray, val type: Int, val laneLength: Int, val segmentLength: Int,
        val lanes: Int, val blockCount: Int, val passes: Int,
    ) {
        private val r = LongArray(WORDS)
        private val tmp = LongArray(WORDS)
        private val zero = LongArray(WORDS)
        private val input = LongArray(WORDS)
        private val address = LongArray(WORDS)

        private fun nextAddresses() {
            input[6]++
            compress(zero, 0, input, 0, address, 0, false)
            compress(zero, 0, address, 0, address, 0, false)
        }

        fun segment(pass: Int, slice: Int, lane: Int) {
            val independent = type == TYPE_I || (type == TYPE_ID && pass == 0 && slice < SYNC_POINTS / 2)
            if (independent) {
                input.fill(0)
                input[0] = pass.toLong(); input[1] = lane.toLong(); input[2] = slice.toLong()
                input[3] = blockCount.toLong(); input[4] = passes.toLong(); input[5] = type.toLong()
            }
            var start = 0
            if (pass == 0 && slice == 0) {
                start = 2
                if (independent) nextAddresses()
            }
            var curr = lane * laneLength + slice * segmentLength + start
            var prev = if (curr % laneLength == 0) curr + laneLength - 1 else curr - 1
            for (i in start until segmentLength) {
                if (curr % laneLength == 1) prev = curr - 1
                val pseudoRand = if (independent) {
                    if (i % WORDS == 0) nextAddresses()
                    address[i % WORDS]
                } else memory[prev * WORDS]
                var refLane = ((pseudoRand ushr 32) % lanes).toInt()
                if (pass == 0 && slice == 0) refLane = lane
                val refIndex = indexAlpha(pass, slice, i, pseudoRand and 0xFFFFFFFFL, refLane == lane)
                val ref = refLane * laneLength + refIndex
                compress(memory, prev * WORDS, memory, ref * WORDS, memory, curr * WORDS, pass > 0)
                curr++; prev++
            }
        }

        private fun indexAlpha(pass: Int, slice: Int, index: Int, j1: Long, sameLane: Boolean): Int {
            val area: Long = if (pass == 0) {
                when {
                    slice == 0 -> (index - 1).toLong()
                    sameLane -> (slice * segmentLength + index - 1).toLong()
                    else -> (slice * segmentLength + if (index == 0) -1 else 0).toLong()
                }
            } else {
                if (sameLane) (laneLength - segmentLength + index - 1).toLong()
                else (laneLength - segmentLength + if (index == 0) -1 else 0).toLong()
            }
            var rel = (j1 * j1) ushr 32
            rel = area - 1 - ((area * rel) ushr 32)
            val startPos = if (pass != 0 && slice != SYNC_POINTS - 1) (slice + 1) * segmentLength else 0
            return ((startPos + rel) % laneLength).toInt()
        }

        /** RFC 9106 3.5: out = P(x ⊕ y) ⊕ x ⊕ y, also ⊕ old out from the second pass (v1.3). */
        private fun compress(x: LongArray, xo: Int, y: LongArray, yo: Int, out: LongArray, oo: Int, xorOld: Boolean) {
            for (w in 0 until WORDS) {
                val v = x[xo + w] xor y[yo + w]
                r[w] = v
                tmp[w] = if (xorOld) v xor out[oo + w] else v
            }
            for (i in 0 until 8) {
                val b = 16 * i
                round(r, b, b + 1, b + 2, b + 3, b + 4, b + 5, b + 6, b + 7, b + 8, b + 9, b + 10, b + 11, b + 12, b + 13, b + 14, b + 15)
            }
            for (i in 0 until 8) {
                val b = 2 * i
                round(r, b, b + 1, b + 16, b + 17, b + 32, b + 33, b + 48, b + 49, b + 64, b + 65, b + 80, b + 81, b + 96, b + 97, b + 112, b + 113)
            }
            for (w in 0 until WORDS) out[oo + w] = tmp[w] xor r[w]
        }

        private fun round(
            v: LongArray, v0: Int, v1: Int, v2: Int, v3: Int, v4: Int, v5: Int, v6: Int, v7: Int,
            v8: Int, v9: Int, v10: Int, v11: Int, v12: Int, v13: Int, v14: Int, v15: Int,
        ) {
            gb(v, v0, v4, v8, v12); gb(v, v1, v5, v9, v13); gb(v, v2, v6, v10, v14); gb(v, v3, v7, v11, v15)
            gb(v, v0, v5, v10, v15); gb(v, v1, v6, v11, v12); gb(v, v2, v7, v8, v13); gb(v, v3, v4, v9, v14)
        }

        private fun gb(v: LongArray, ai: Int, bi: Int, ci: Int, di: Int) {
            var a = v[ai]; var b = v[bi]; var c = v[ci]; var d = v[di]
            a = blaMka(a, b); d = (d xor a).rotateRight(32)
            c = blaMka(c, d); b = (b xor c).rotateRight(24)
            a = blaMka(a, b); d = (d xor a).rotateRight(16)
            c = blaMka(c, d); b = (b xor c).rotateRight(63)
            v[ai] = a; v[bi] = b; v[ci] = c; v[di] = d
        }

        private fun blaMka(x: Long, y: Long): Long = x + y + 2 * ((x and 0xFFFFFFFFL) * (y and 0xFFFFFFFFL))
    }

    private fun le32(b: ByteArray, o: Int, v: Int) {
        b[o] = v.toByte(); b[o + 1] = (v ushr 8).toByte(); b[o + 2] = (v ushr 16).toByte(); b[o + 3] = (v ushr 24).toByte()
    }

    internal fun le64(b: ByteArray, o: Int): Long {
        var v = 0L
        for (i in 7 downTo 0) v = (v shl 8) or (b[o + i].toLong() and 0xFF)
        return v
    }

    internal fun put64(b: ByteArray, o: Int, v: Long) {
        for (i in 0 until 8) b[o + i] = (v ushr (8 * i)).toByte()
    }
}

/** Unkeyed BLAKE2b (RFC 7693) with an output of 1 to 64 bytes. */
internal class Blake2b(private val outLength: Int) {
    private val h = IV.copyOf()
    private val buf = ByteArray(128)
    private var bufLen = 0
    private var counter = 0L // bytes compressed so far (inputs here are far below 2^64)
    private val m = LongArray(16)
    private val v = LongArray(16)

    init {
        require(outLength in 1..64) { "BLAKE2b output must be 1 to 64 bytes" }
        h[0] = h[0] xor (0x01010000L or outLength.toLong())
    }

    fun update(data: ByteArray, offset: Int = 0, length: Int = data.size - offset): Blake2b {
        var off = offset
        var len = length
        while (len > 0) {
            // Keep the last block in the buffer: it must be compressed with the final flag.
            if (bufLen == 128) { counter += 128; compress(buf, 0, false); bufLen = 0 }
            val n = minOf(128 - bufLen, len)
            data.copyInto(buf, bufLen, off, off + n)
            bufLen += n; off += n; len -= n
        }
        return this
    }

    private val word = ByteArray(4)
    fun int(x: Int): Blake2b {
        word[0] = x.toByte(); word[1] = (x ushr 8).toByte(); word[2] = (x ushr 16).toByte(); word[3] = (x ushr 24).toByte()
        return update(word)
    }

    fun digest(): ByteArray {
        counter += bufLen
        buf.fill(0, bufLen, 128)
        compress(buf, 0, true)
        val full = ByteArray(64)
        for (i in 0 until 8) Argon2.put64(full, i * 8, h[i])
        return full.copyOf(outLength)
    }

    private fun compress(block: ByteArray, o: Int, last: Boolean) {
        for (i in 0 until 16) m[i] = Argon2.le64(block, o + i * 8)
        h.copyInto(v, 0)
        IV.copyInto(v, 8)
        v[12] = v[12] xor counter
        if (last) v[14] = v[14].inv()
        for (round in 0 until 12) {
            val s = SIGMA[round % 10]
            g(0, 4, 8, 12, m[s[0]], m[s[1]]); g(1, 5, 9, 13, m[s[2]], m[s[3]])
            g(2, 6, 10, 14, m[s[4]], m[s[5]]); g(3, 7, 11, 15, m[s[6]], m[s[7]])
            g(0, 5, 10, 15, m[s[8]], m[s[9]]); g(1, 6, 11, 12, m[s[10]], m[s[11]])
            g(2, 7, 8, 13, m[s[12]], m[s[13]]); g(3, 4, 9, 14, m[s[14]], m[s[15]])
        }
        for (i in 0 until 8) h[i] = h[i] xor v[i] xor v[i + 8]
    }

    private fun g(a: Int, b: Int, c: Int, d: Int, x: Long, y: Long) {
        v[a] = v[a] + v[b] + x; v[d] = (v[d] xor v[a]).rotateRight(32)
        v[c] = v[c] + v[d]; v[b] = (v[b] xor v[c]).rotateRight(24)
        v[a] = v[a] + v[b] + y; v[d] = (v[d] xor v[a]).rotateRight(16)
        v[c] = v[c] + v[d]; v[b] = (v[b] xor v[c]).rotateRight(63)
    }

    private companion object {
        val IV = longArrayOf(
            0x6a09e667f3bcc908uL.toLong(), 0xbb67ae8584caa73buL.toLong(), 0x3c6ef372fe94f82buL.toLong(), 0xa54ff53a5f1d36f1uL.toLong(),
            0x510e527fade682d1uL.toLong(), 0x9b05688c2b3e6c1fuL.toLong(), 0x1f83d9abfb41bd6buL.toLong(), 0x5be0cd19137e2179uL.toLong(),
        )
        val SIGMA = arrayOf(
            intArrayOf(0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15),
            intArrayOf(14, 10, 4, 8, 9, 15, 13, 6, 1, 12, 0, 2, 11, 7, 5, 3),
            intArrayOf(11, 8, 12, 0, 5, 2, 15, 13, 10, 14, 3, 6, 7, 1, 9, 4),
            intArrayOf(7, 9, 3, 1, 13, 12, 11, 14, 2, 6, 5, 10, 4, 0, 15, 8),
            intArrayOf(9, 0, 5, 7, 2, 4, 10, 15, 14, 1, 11, 12, 6, 8, 3, 13),
            intArrayOf(2, 12, 6, 10, 0, 11, 8, 3, 4, 13, 7, 5, 15, 14, 1, 9),
            intArrayOf(12, 5, 1, 15, 14, 13, 4, 10, 0, 7, 6, 3, 9, 2, 8, 11),
            intArrayOf(13, 11, 7, 14, 12, 1, 3, 9, 5, 0, 15, 4, 8, 6, 2, 10),
            intArrayOf(6, 15, 14, 9, 11, 3, 0, 8, 12, 2, 13, 7, 1, 4, 10, 5),
            intArrayOf(10, 2, 8, 4, 7, 6, 1, 5, 15, 11, 9, 14, 3, 12, 13, 0),
        )
    }
}
