package com.daffyderp.rhylotic.core.data.importer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class Argon2Test {
    private fun hex(b: ByteArray) = b.joinToString("") { "%02x".format(it) }
    private fun unhex(s: String) = s.replace(" ", "").chunked(2).map { it.toInt(16).toByte() }.toByteArray()

    // RFC 9106 section 5: 32 bytes of 01, 16 of 02, secret 8 of 03, associated data 12 of 04.
    private fun rfc(type: Int) = hex(Argon2.hash(
        type, password = ByteArray(32) { 1 }, salt = ByteArray(16) { 2 }, memoryKiB = 32, iterations = 3, parallelism = 4,
        tagLength = 32, secret = ByteArray(8) { 3 }, associated = ByteArray(12) { 4 },
    ))

    @Test fun rfc9106Argon2id() = assertEquals("0d640df58d78766c08c037a34a8b53c9d01ef0452d75b65eb52520e96b01e659", rfc(Argon2.TYPE_ID))
    @Test fun rfc9106Argon2d() = assertEquals("512b391b6f1162975371d30919734294f868e3be3984f3c1a13a4db9fabe4acb", rfc(Argon2.TYPE_D))
    @Test fun rfc9106Argon2i() = assertEquals("c814d9d1dc7f37aa13f0d77f2494bda1c8de6b016dd388d29952a4c4672b6ce8", rfc(Argon2.TYPE_I))

    // RFC 7693 appendix A and Python's hashlib.blake2b.
    @Test fun blake2bMatchesReference() {
        fun b2(len: Int, data: ByteArray) = hex(Blake2b(len).update(data).digest())
        assertEquals("786a02f742015903c6c6fd852552d272912f4740e15847618a86e217f71f5419d25e1031afee585313896444934eb04b903a685b1448b755d56f701afe9be2ce", b2(64, ByteArray(0)))
        assertEquals("ba80a53f981c4d0d6a2797b69f12f6e94c212f14685ac4b74b12bb6fdbffa2d17d87c5392aab792dc252d5de4533cc9518d38aa8dbf1925ab92386edd4009923", b2(64, "abc".toByteArray()))
        assertEquals("bddd813c634239723171ef3fee98579b94964e3bb1cb3e427262c8c068d52319", b2(32, "abc".toByteArray()))
        assertEquals("65e05d1cecbb370304bc5213f53b9b0093208aea", b2(20, ByteArray(300) { (it % 251).toByte() }))
        // Exactly two full blocks: the last one must still get the final flag.
        assertEquals("93463ac058b6163eb43be3f5bb32b28541498f4e3366f1effe253ad44e1e076e41c3616046027c82a7124f8f4746668ad10b12e8e25a95ac8f3151df01cd5a93", b2(64, ByteArray(256) { (it % 251).toByte() }))
        // Fed in pieces gives the same as all at once.
        val data = ByteArray(300) { (it % 251).toByte() }
        val pieces = Blake2b(20).update(data, 0, 1).update(data, 1, 127).update(data, 128, 128).update(data, 256, 44).digest()
        assertEquals("65e05d1cecbb370304bc5213f53b9b0093208aea", hex(pieces))
    }

    /**
     * Odd settings the RFC vectors don't reach (memory not a multiple of 4 x lanes, tags longer
     * than one BLAKE2b output, several lanes, many passes), as BouncyCastle 1.78.1 computed them.
     */
    @Test fun matchesBouncyCastleOnOddSettings() {
        fun tag(type: Int, pw: String, salt: String, m: Int, t: Int, p: Int, len: Int, k: String = "", x: String = "") =
            hex(Argon2.hash(type, unhex(pw), unhex(salt), m, t, p, len, unhex(k), unhex(x)))
        assertEquals("1f9272a586da626973e57b9abbe1d34062445a0ee496f1e4031f802c738dc165",
            tag(Argon2.TYPE_ID, "4020bf67ca3fabe7dc3147f945", "20aabd26420972f8d80c48fa7ba9002f", 37, 1, 1, 32))
        assertEquals("7ce2b90777e0e05b5fc6bed8fb87e369663ee15949721ab697b43df6759101b612e66e437901a2d70efc28f2dbf0fc63f24fa551875d9a08d06776615811c58617b3344f0d23a6af7511e9dc3e69242531021e473b5902592f896b7dc8c159b7ed52d3c6",
            tag(Argon2.TYPE_ID, "c6132dacdfbf5a4b1fb79dba", "743b5af1e1f2d3976124091db519e215", 64, 2, 3, 100))
        assertEquals("bfaa06644ae446fbe8a72ebeaac1111f",
            tag(Argon2.TYPE_I, "96f81c7b45ffdecd49", "4d35a35d5f23ec7b62554c512dc211b3", 300, 3, 2, 16))
        assertEquals("545d10acf601ae143d74e1c9aa116878d5ab2d19270b3b465ab79366d267ab0975b6bd53edfae893521224c7725f660c7052527248a7621cd37db7647e651c5a",
            tag(Argon2.TYPE_D, "50b49571122a92747e187ef4b18c4204", "303161e877fa9b386d5adb05e87d6c40", 129, 2, 4, 64, "385acc823a163ac7", "9c0b3524ae"))
        assertEquals("4475092c0e66248ea24765ac4516e83a63f839d8ca05f49e72486b19b7b6d7bef851c9dedb0dccdbd76a8925a15b04e80067face69e5d8644fd872a352548088ce",
            tag(Argon2.TYPE_ID, "495358981dfc1b41d2f519b1fc0fccc92fdfc1ee8f02fc", "8a261235bdeeb897fcc0a5def5ee5967", 1000, 1, 1, 65))
        assertEquals("91916929dce14cfd7355b73f5fd66b82645afd08d05746124ab59611e845c97b",
            tag(Argon2.TYPE_ID, "4065603108c9a3fb43cd66f4b5b28a66b2470037063440224163a6", "eb0f39cfd0c6668ae37453b8efecfbcd", 4100, 2, 1, 32))
    }

    @Test fun badSettingsAreRefused() {
        assertThrows(IllegalArgumentException::class.java) { Argon2.hash(Argon2.TYPE_ID, ByteArray(4), ByteArray(4), 64, 1, 1) }
        assertThrows(IllegalArgumentException::class.java) { Argon2.hash(Argon2.TYPE_ID, ByteArray(4), ByteArray(16), 64, 0, 1) }
        assertThrows(IllegalArgumentException::class.java) { Argon2.hash(Argon2.TYPE_ID, ByteArray(4), ByteArray(16), 15, 1, 2) }
        assertThrows(IllegalArgumentException::class.java) { Argon2.hash(Argon2.TYPE_ID, ByteArray(4), ByteArray(16), 64, 1, 0) }
        assertThrows(IllegalArgumentException::class.java) { Argon2.hash(7, ByteArray(4), ByteArray(16), 64, 1, 1) }
    }

    /** Libraries 2's settings (64 MiB, 3 passes, 1 lane) must not leave the import hanging. */
    @Test fun libraries2SettingsAreQuick() {
        val salt = unhex("03224160 7f9ebddc fb1a3958 7796b5d4")
        Argon2.hash(Argon2.TYPE_ID, "warm".toByteArray(), salt, 1024, 1, 1) // JIT warm-up
        val start = System.nanoTime()
        val tag = Argon2.hash(Argon2.TYPE_ID, "2468".toByteArray(), salt, 65536, 3, 1)
        val ms = (System.nanoTime() - start) / 1_000_000
        assertEquals(32, tag.size)
        assertTrue("Argon2id 64 MiB x3 took $ms ms", ms < 10_000)
    }
}
