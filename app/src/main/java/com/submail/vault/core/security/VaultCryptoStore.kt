package com.submail.vault.core.security

import android.content.Context
import androidx.datastore.core.CorruptionException
import androidx.datastore.core.DataStore
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.Serializer
import com.google.crypto.tink.StreamingAead
import com.google.crypto.tink.integration.android.AndroidKeysetManager
import com.google.crypto.tink.streamingaead.PredefinedStreamingAeadParameters
import com.google.crypto.tink.streamingaead.StreamingAeadConfig
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.SecureRandom
import java.util.Base64

@Serializable
data class AccountTokenRecord(
    val accountId: String,
    val email: String,
    val accessToken: String,
    val refreshToken: String,
    val expiresAtEpochMs: Long,
    val historyId: String? = null,
    val scope: String = "https://www.googleapis.com/auth/gmail.modify",
    val isLockedIndividually: Boolean = false
)

@Serializable
data class VaultSecrets(
    val sqlCipherPassphraseB64: String = "",
    val accounts: Map<String, AccountTokenRecord> = emptyMap(),
    val lockMode: VaultLockMode = VaultLockMode.TIMED_GRACE_PERIOD,
    val gracePeriodMinutes: Int = 5
)

private class TinkVaultSerializer(
    private val streamingAead: StreamingAead
) : Serializer<VaultSecrets> {
    private val associatedData = "submail-vault-v1".toByteArray(Charsets.UTF_8)
    private val json = Json { ignoreUnknownKeys = true }
    override val defaultValue: VaultSecrets = VaultSecrets()

    override suspend fun readFrom(input: InputStream): VaultSecrets = try {
        streamingAead.newDecryptingStream(input, associatedData).bufferedReader().use { reader ->
            val raw = reader.readText()
            if (raw.isBlank()) defaultValue else json.decodeFromString(raw)
        }
    } catch (e: Exception) {
        throw CorruptionException("Failed to decrypt VaultSecrets", e)
    }

    override suspend fun writeTo(t: VaultSecrets, output: OutputStream) {
        streamingAead.newEncryptingStream(output, associatedData).bufferedWriter().use { writer ->
            writer.write(json.encodeToString(t))
        }
    }
}

class VaultCryptoStore(context: Context) {
    private val appContext = context.applicationContext
    val keyInfo: MasterKeyResult
    private val dataStore: DataStore<VaultSecrets>

    init {
        StreamingAeadConfig.register()
        keyInfo = StrongBoxKeyManager.ensureMasterKey(appContext)
        val keysetHandle = AndroidKeysetManager.Builder()
            .withSharedPref(appContext, "submail_tink_keyset", "submail_tink_prefs")
            .withKeyTemplate(PredefinedStreamingAeadParameters.AES256_GCM_HKDF_4KB)
            .withMasterKeyUri(keyInfo.uri)
            .build()
            .keysetHandle

        val streamingAead = keysetHandle.getPrimitive(StreamingAead::class.java)
        dataStore = DataStoreFactory.create(
            serializer = TinkVaultSerializer(streamingAead),
            produceFile = { File(appContext.filesDir, "datastore/vault_secrets.pb") }
        )
    }

    suspend fun getOrCreateSqlCipherPassphrase(): ByteArray {
        val current = dataStore.data.first()
        if (current.sqlCipherPassphraseB64.isNotBlank()) {
            return Base64.getDecoder().decode(current.sqlCipherPassphraseB64)
        }
        val bytes = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val encoded = Base64.getEncoder().encodeToString(bytes)
        dataStore.updateData { it.copy(sqlCipherPassphraseB64 = encoded) }
        return bytes
    }

    suspend fun saveAccount(record: AccountTokenRecord) {
        dataStore.updateData { it.copy(accounts = it.accounts + (record.accountId to record)) }
    }

    suspend fun removeAccount(accountId: String) {
        dataStore.updateData { it.copy(accounts = it.accounts - accountId) }
    }

    suspend fun updateLockSettings(mode: VaultLockMode, graceMinutes: Int) {
        dataStore.updateData { it.copy(lockMode = mode, gracePeriodMinutes = graceMinutes) }
    }

    fun observeSecrets() = dataStore.data
}
