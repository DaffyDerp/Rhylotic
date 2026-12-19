package com.daffyderp.rhylotic.feature.notes

import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.daffyderp.rhylotic.core.data.LockRepository
import com.daffyderp.rhylotic.core.data.NoteVault
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Fingerprint (or face, where it's strong biometrics) for locked notes. A Keystore key that
 * only works after biometric confirmation wraps the vault key; the password still works too.
 * Adding a new fingerprint invalidates the key, so fingerprint has to be turned on again.
 */
object BiometricLock {
    private const val ALIAS = "rhylotic-vault-biometric"

    fun available(context: Context): Boolean =
        BiometricManager.from(context).canAuthenticate(BIOMETRIC_STRONG) == BiometricManager.BIOMETRIC_SUCCESS

    fun enabled(locks: LockRepository): Boolean = locks.vault?.byBiometric != null

    private fun keystore() = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    private fun key(create: Boolean): SecretKey? {
        (keystore().getKey(ALIAS, null) as? SecretKey)?.let { return it }
        if (!create) return null
        val spec = KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256).setUserAuthenticationRequired(true).setInvalidatedByBiometricEnrollment(true)
            .apply { if (Build.VERSION.SDK_INT >= 30) setUserAuthenticationParameters(0, KeyProperties.AUTH_BIOMETRIC_STRONG) }
            .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply { init(spec) }.generateKey()
    }

    private fun prompt(activity: FragmentActivity, title: String, cipher: Cipher, onCipher: (Cipher) -> Unit, onError: (String) -> Unit) {
        val info = BiometricPrompt.PromptInfo.Builder().setTitle(title).setSubtitle("Locked notes").setNegativeButtonText("Use password").setAllowedAuthenticators(BIOMETRIC_STRONG).build()
        BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) { result.cryptoObject?.cipher?.let(onCipher) ?: onError("The fingerprint didn't unlock the key.") }
            override fun onAuthenticationError(code: Int, msg: CharSequence) {
                if (code != BiometricPrompt.ERROR_NEGATIVE_BUTTON && code != BiometricPrompt.ERROR_USER_CANCELED) onError(msg.toString())
            }
        }).authenticate(info, BiometricPrompt.CryptoObject(cipher))
    }

    /** Turns fingerprint on. The vault must already be open (the password was just entered). */
    fun enable(activity: FragmentActivity, locks: LockRepository, onDone: (String?) -> Unit) {
        val vaultKey = locks.openKey() ?: return onDone("Unlock with the password first.")
        val v = locks.vault ?: return onDone("Set a lock password first.")
        val cipher = try { Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key(create = true)) } }
        catch (e: KeyPermanentlyInvalidatedException) { reset(); return enable(activity, locks, onDone) }
        catch (e: Exception) { return onDone("This phone's key store isn't available.") }
        prompt(activity, "Use your fingerprint for locked notes", cipher, { c -> locks.saveVault(NoteVault.wrapForBiometric(v, vaultKey, c)); onDone(null) }, onDone)
    }

    /** Opens the vault with a fingerprint. */
    fun unlock(activity: FragmentActivity, locks: LockRepository, onDone: (String?) -> Unit) {
        val v = locks.vault ?: return onDone("No locked notes yet.")
        val iv = NoteVault.biometricIv(v) ?: return onDone("Fingerprint isn't on for locked notes.")
        val cipher = try { Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, key(create = false) ?: throw IllegalStateException(), GCMParameterSpec(128, iv)) } }
        catch (e: KeyPermanentlyInvalidatedException) { disable(locks); return onDone("A fingerprint was added or removed, so fingerprint unlock was turned off. Use the password, then turn it on again in Settings.") }
        catch (e: Exception) { disable(locks); return onDone("Fingerprint unlock stopped working on this phone. Use the password.") }
        prompt(activity, "Unlock locked notes", cipher, { c ->
            val k = NoteVault.unwrapWithBiometric(v, c)
            if (k == null) onDone("The fingerprint didn't unlock the vault. Use the password.") else { locks.openWith(k); onDone(null) }
        }, onDone)
    }

    fun disable(locks: LockRepository) {
        locks.vault?.let { locks.saveVault(it.copy(byBiometric = null)) }
        reset()
    }

    private fun reset() { runCatching { keystore().deleteEntry(ALIAS) } }
}
