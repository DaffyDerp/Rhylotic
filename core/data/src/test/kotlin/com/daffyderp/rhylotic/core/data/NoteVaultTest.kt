package com.daffyderp.rhylotic.core.data

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.spec.GCMParameterSpec

/** Robolectric for org.json; the crypto is the JVM's own. */
@RunWith(RobolectricTestRunner::class)
class NoteVaultTest {
    private val fast = 1_000 // tests don't need 600k rounds

    @Test fun passwordUnlocksAndWrongPasswordDoesNot() {
        val (vault, key) = NoteVault.create("tea and moss".toCharArray(), fast)
        assertEquals(key.encoded.toList(), NoteVault.unlock(vault, "tea and moss".toCharArray())!!.encoded.toList())
        assertNull(NoteVault.unlock(vault, "tea and mos".toCharArray()))
        val back = NoteVault.Vault.fromJson(vault.toJson())!!
        assertEquals(vault, back)
    }

    @Test fun notesSealAndOpenAndTamperingIsCaught() {
        val (_, key) = NoteVault.create("pw".toCharArray(), fast)
        val p = NoteVault.seal(key, NoteVault.Locked("Diary", "Dear diary, the knives are sharp.", hideTitle = true))
        assertFalse(p.contains("Diary") || p.contains("knives"))
        assertEquals(NoteVault.Locked("Diary", "Dear diary, the knives are sharp.", true), NoteVault.open(key, p))
        val broken = p.substring(0, p.length - 4) + (if (p.endsWith("AAAA")) "BBBB" else "AAAA")
        assertNull(NoteVault.open(key, broken))
        val (_, other) = NoteVault.create("pw".toCharArray(), fast)
        assertNull("another vault's key opens nothing", NoteVault.open(other, p))
    }

    @Test fun changingThePasswordKeepsTheSameKey() {
        val (vault, key) = NoteVault.create("old".toCharArray(), fast)
        val p = NoteVault.seal(key, NoteVault.Locked("A", "B", false))
        val changed = NoteVault.changePassword(vault, key, "new".toCharArray())
        assertNull(NoteVault.unlock(changed, "old".toCharArray()))
        assertNotNull(NoteVault.open(NoteVault.unlock(changed, "new".toCharArray())!!, p))
    }

    @Test fun biometricWrapRoundTripsWithAKeystoreLikeCipher() {
        val (vault, key) = NoteVault.create("pw".toCharArray(), fast)
        val hw = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey() // stands in for the Keystore key
        val enc = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, hw) }
        val wrapped = NoteVault.wrapForBiometric(vault, key, enc)
        val dec = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, hw, GCMParameterSpec(128, NoteVault.biometricIv(wrapped))) }
        assertEquals(key.encoded.toList(), NoteVault.unwrapWithBiometric(wrapped, dec)!!.encoded.toList())
        assertEquals(wrapped, NoteVault.Vault.fromJson(wrapped.toJson()))
    }

    @Test fun recoveryKeyOpensTheVaultAndForgivesHowItIsTyped() {
        val (v0, key) = NoteVault.create("moss".toCharArray(), iterations = 1000)
        val (v, text) = NoteVault.withRecoveryKey(v0, key)
        assertEquals(52 + 12, text.length) // 52 characters in groups of four
        val back = NoteVault.Vault.fromJson(v.toJson())!!
        assertEquals(v, back)
        assertArrayEquals(key.encoded, NoteVault.unlockWithRecovery(back, text)!!.encoded)
        val sloppy = text.lowercase().replace("-", " ").replace('0', 'o').replace('1', 'l')
        assertArrayEquals(key.encoded, NoteVault.unlockWithRecovery(back, sloppy)!!.encoded)
        assertNull(NoteVault.unlockWithRecovery(back, text.dropLast(3) + "ZZZ"))
        assertNull(NoteVault.unlockWithRecovery(back, "short"))
        assertNull(NoteVault.unlockWithRecovery(v0, text)) // no recovery wrap
    }

    @Test fun recoveryKeyTextRoundTrips() {
        repeat(50) { val raw = RecoveryKey.random(); assertArrayEquals(raw, RecoveryKey.decode(RecoveryKey.encode(raw))) }
    }
}
