package com.daffyderp.rhylotic.core.data

import com.daffyderp.rhylotic.core.data.importer.Libraries2Vault
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Vectors made by tools/l2_vault_vectors.js with hash-wasm and WebCrypto, the way Libraries 2 sealed notes. */
@RunWith(RobolectricTestRunner::class)
class Libraries2VaultTest {
    private val payload = "{\"v\": 1, \"iv\": \"CypJaIemxeQDIkFg\", \"data\": \"8CtrfH+wbpZwRzpZ++O4e5Vo1LRDkS9r27cyfexsHHKiFxzDKA00CCKVQZjlF/c+T5IAvX4IP1PFzULjjcAgRO7tPnDQyCL/9yWUw4pkEiNWsZIxMD/3I+r7v1m47yH1178wf82avQpujfoQh0jh7OjyO+bZqqRLhonVZgGQn216yHq2UlPk0A==\"}"
    private val argon = "{\"v\": 2, \"kdf\": {\"algorithm\": \"argon2id\", \"params\": {\"memory\": 65536, \"iterations\": 3, \"parallelism\": 1}, \"salt\": \"AyJBYH+evdz7GjlYd5a11A==\"}, \"iv\": \"BSRDYoGgv979HDta\", \"wrapped\": \"xu/y/pnDNPldlf/ZxdhiBTZ59kJx4yZ9qkmZJ2FBniei2H2k8MlFCB6dEV+CpnVT\", \"recovery\": {\"iv\": \"CShHZoWkw+IBID9e\", \"wrapped\": \"Jvl4/dOmRLpH7qO5nHPVcaPuFR9CFriTZmcDpHIVZmyG7O5Vsagl+TEOT/gDLXxP\"}, \"pinLength\": 4}"
    private val pbkdf = "{\"v\": 2, \"kdf\": {\"algorithm\": \"pbkdf2-sha256\", \"iterations\": 1000, \"salt\": \"AyJBYH+evdz7GjlYd5a11A==\"}, \"iv\": \"BSRDYoGgv979HDta\", \"wrapped\": \"pwScdprZyvr37eg+2kY3gbiykmwZ5xkdgdR2oLd7QXlzRR9h5JP/uRL+ulPiFekc\"}"
    private val legacy = "{\"v\": 1, \"salt\": \"AyJBYH+evdz7GjlYd5a11A==\", \"iv\": \"BSRDYoGgv979HDta\", \"wrapped\": \"MsHPvJv9ZP+XfxgP1TJQy/JkAy03+fx63BATaNK3WX1wJIRjJJpNxSV8MmcqIkrp\"}"
    private val recovery = "1MP4-PTM9-N33Y-C194-8DH8-385Z-VVYH-RETT-F6CB-FNQN-2GSN-4WCG-NZ70"

    private fun check(key: ByteArray?) {
        val u = Libraries2Vault.open(key!!, payload)!!
        assertEquals("Diary", u.title)
        assertEquals("Dear diary, the paring knife is finally sharp.", u.body)
        assertEquals("calm", u.props["mood"])
        assertEquals(listOf("private"), u.tags)
    }

    @Test fun argon2idVaultOpensWithThePin() { check(Libraries2Vault.unlockWithPin(argon, "2468")); assertNull(Libraries2Vault.unlockWithPin(argon, "2469")) }
    @Test fun pbkdf2VaultOpensWithThePin() = check(Libraries2Vault.unlockWithPin(pbkdf, "2468"))
    @Test fun legacyVaultOpensWithThePin() = check(Libraries2Vault.unlockWithPin(legacy, "2468"))
    @Test fun recoveryKeyOpensItToo() {
        check(Libraries2Vault.unlockWithRecovery(argon, recovery))
        check(Libraries2Vault.unlockWithRecovery(argon, recovery.lowercase().replace("-", " ")))
        assertNull(Libraries2Vault.unlockWithRecovery(argon, "AAAA-BBBB"))
    }
}
