package com.submail.vault.core.network

import com.submail.vault.core.auth.PkceAuthHelper
import com.submail.vault.core.security.AccountTokenRecord
import com.submail.vault.core.security.VaultCryptoStore
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.forms.submitForm
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.http.Parameters
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.concurrent.ConcurrentHashMap

@Serializable
data class TokenResponse(
    @SerialName("access_token") val accessToken: String,
    @SerialName("expires_in") val expiresIn: Long,
    @SerialName("refresh_token") val refreshToken: String? = null
)

@Serializable
data class HistoryListResponse(val history: List<HistoryEntry> = emptyList(), val historyId: String? = null)

@Serializable
data class HistoryEntry(val id: String, val messagesAdded: List<HistoryMessageWrapper> = emptyList())

@Serializable
data class HistoryMessageWrapper(val message: MessageStub)

@Serializable
data class MessageStub(val id: String, val threadId: String)

@Serializable
data class MessageMetadataResponse(
    val id: String,
    val threadId: String,
    val labelIds: List<String> = emptyList(),
    val snippet: String = "",
    val internalDate: String = "0",
    val payload: MessagePayload? = null
)

@Serializable
data class MessagePayload(val headers: List<MessageHeader> = emptyList())

@Serializable
data class MessageHeader(val name: String, val value: String)

class GmailApiClient(private val clientId: String, private val cryptoStore: VaultCryptoStore) {
    private val refreshLocks = ConcurrentHashMap<String, Mutex>()
    private val http = HttpClient(OkHttp) { install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) } }

    suspend fun refreshIfNeeded(account: AccountTokenRecord, nowMs: Long = System.currentTimeMillis()): AccountTokenRecord {
        if (nowMs < account.expiresAtEpochMs - 60_000L) return account
        val lock = refreshLocks.getOrPut(account.accountId) { Mutex() }
        return lock.withLock {
            val response: TokenResponse = http.submitForm(
                url = PkceAuthHelper.TOKEN_ENDPOINT,
                formParameters = Parameters.build {
                    append("client_id", clientId)
                    append("grant_type", "refresh_token")
                    append("refresh_token", account.refreshToken)
                }
            ).body()
            val updated = account.copy(
                accessToken = response.accessToken,
                expiresAtEpochMs = nowMs + response.expiresIn * 1000L,
                refreshToken = response.refreshToken ?: account.refreshToken
            )
            cryptoStore.saveAccount(updated)
            updated
        }
    }

    suspend fun fetchHistoryDelta(account: AccountTokenRecord, startHistoryId: String): HistoryListResponse {
        val fresh = refreshIfNeeded(account)
        return http.get("https://gmail.googleapis.com/gmail/v1/users/me/history") {
            bearerAuth(fresh.accessToken)
            parameter("startHistoryId", startHistoryId)
            parameter("historyTypes", "messageAdded")
            parameter("fields", "historyId,history(id,messagesAdded/message(id,threadId))")
        }.body()
    }

    suspend fun fetchMessageMetadata(account: AccountTokenRecord, messageId: String): MessageMetadataResponse {
        val fresh = refreshIfNeeded(account)
        return http.get("https://gmail.googleapis.com/gmail/v1/users/me/messages/$messageId") {
            bearerAuth(fresh.accessToken)
            parameter("format", "metadata")
            parameter("metadataHeaders", "From")
            parameter("metadataHeaders", "Subject")
            parameter("metadataHeaders", "Date")
            parameter("metadataHeaders", "Authentication-Results")
            parameter("fields", "id,threadId,labelIds,snippet,internalDate,payload/headers")
        }.body()
    }
}
