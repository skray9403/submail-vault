package com.submail.vault.core.security

import android.content.Context
import android.content.pm.PackageManager
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.security.keystore.StrongBoxUnavailableException
import java.security.KeyStore
import java.security.ProviderException
import javax.crypto.KeyGenerator

enum class BackingTier { STRONGBOX, TEE }

data class MasterKeyResult(
    val uri: String,
    val tier: BackingTier
)

object StrongBoxKeyManager {
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    const val DEFAULT_MASTER_ALIAS = "submail_vault_master_kek"

    fun ensureMasterKey(
        context: Context,
        alias: String = DEFAULT_MASTER_ALIAS,
        requireUnlockedDevice: Boolean = true,
        requireBiometricPerUse: Boolean = false
    ): MasterKeyResult {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val hasStrongBox = context.packageManager
            .hasSystemFeature(PackageManager.FEATURE_STRONGBOX_KEYSTORE)

        if (!keyStore.containsAlias(alias)) {
            if (hasStrongBox) {
                try {
                    generateAesKey(alias, strongBox = true, requireUnlockedDevice, requireBiometricPerUse)
                    return MasterKeyResult("android-keystore://$alias", BackingTier.STRONGBOX)
                } catch (_: StrongBoxUnavailableException) {
                } catch (_: ProviderException) {
                }
            }
            generateAesKey(alias, strongBox = false, requireUnlockedDevice, requireBiometricPerUse)
            return MasterKeyResult("android-keystore://$alias", BackingTier.TEE)
        }

        val tier = if (hasStrongBox) BackingTier.STRONGBOX else BackingTier.TEE
        return MasterKeyResult("android-keystore://$alias", tier)
    }

    private fun generateAesKey(
        alias: String,
        strongBox: Boolean,
        requireUnlockedDevice: Boolean,
        requireBiometricPerUse: Boolean
    ) {
        val spec = KeyGenParameterSpec.Builder(
            alias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        ).apply {
            setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            setKeySize(256)
            setIsStrongBoxBacked(strongBox)
            setUnlockedDeviceRequired(requireUnlockedDevice)
            if (requireBiometricPerUse) {
                setUserAuthenticationRequired(true)
                setUserAuthenticationParameters(
                    0,
                    KeyProperties.AUTH_BIOMETRIC_STRONG or KeyProperties.AUTH_DEVICE_CREDENTIAL
                )
                setInvalidatedByBiometricEnrollment(true)
            }
        }.build()

        KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE).apply {
            init(spec)
            generateKey()
        }
    }
}
