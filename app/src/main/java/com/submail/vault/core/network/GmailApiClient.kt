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
import io.ktor.http.isSuccess
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap

@Serializable
data class TokenResponse(
    @SerialName("access_token") val accessToken: String,
    @SerialName("expires_in") val expiresIn: Long,
    @SerialName("refresh_token") val refreshToken: String? = null,
    @SerialName("scope") val scope: String? = null
)

@Serializable
data class GmailProfileResponse(
    val emailAddress: String,
    val historyId: String? = null
)

@Serializable
data class MessageListResponse(
    val messages: List<MessageStub> = emptyList(),
    val nextPageToken: String? = null
)

@Serializable
data class HistoryListResponse(
    val history: List<HistoryEntry> = emptyList(),
    val historyId: String? = null
)

@Serializable
data class HistoryEntry(
    val id: String,
    val messagesAdded: List<HistoryMessageWrapper> = emptyList()
)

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
data class MessageFullResponse(
    val id: String,
    val threadId: String,
    val payload: MessageMimePart? = null
)

@Serializable
data class MessageMimePart(
    val mimeType: String = "",
    val body: MessageBody? = null,
    val parts: List<MessageMimePart> = emptyList()
)

@Serializable
data class MessageBody(val data: String? = null)

@Serializable
data class MessagePayload(val headers: List<MessageHeader> = emptyList())

@Serializable
data class MessageHeader(val name: String, val value: String)

class GmailApiException(val statusCode: Int, message: String) : Exception(message)

class GmailApiClient(private val clientId: String, private val cryptoStore: VaultCryptoStore) {
    private val refreshLocks = ConcurrentHashMap<String, Mutex>()
    private val http = HttpClient(OkHttp) {
        install(ContentNegotiation) {
            json(Json { ignoreUnknownKeys = true })
        }
    }

    suspend fun exchangeCodeForTokens(
        code: String,
        codeVerifier: String,
        redirectUri: String
    ): TokenResponse {
        val response = http.submitForm(
            url = PkceAuthHelper.TOKEN_ENDPOINT,
            formParameters = Parameters.build {
                append("client_id", clientId)
                append("code", code)
                append("code_verifier", codeVerifier)
                append("grant_type", "authorization_code")
                append("redirect_uri", redirectUri)
            }
        )
        if (!response.status.isSuccess()) {
            throw GmailApiException(response.status.value, "Token exchange failed (${response.status.value}).")
        }
        return response.body()
    }

    suspend fun fetchUserProfile(accessToken: String): GmailProfileResponse {
        val response = http.get("https://gmail.googleapis.com/gmail/v1/users/me/profile") {
            bearerAuth(accessToken)
        }
        if (!response.status.isSuccess()) {
            throw GmailApiException(response.status.value, "Profile fetch failed (${response.status.value}).")
        }
        return response.body()
    }

    suspend fun refreshIfNeeded(
        account: AccountTokenRecord,
        nowMs: Long = System.currentTimeMillis()
    ): AccountTokenRecord {
        if (nowMs < account.expiresAtEpochMs - 60_000L) return account
        val lock = refreshLocks.getOrPut(account.accountId) { Mutex() }
        return lock.withLock {
            val response = http.submitForm(
                url = PkceAuthHelper.TOKEN_ENDPOINT,
                formParameters = Parameters.build {
                    append("client_id", clientId)
                    append("grant_type", "refresh_token")
                    append("refresh_token", account.refreshToken)
                }
            )
            if (!response.status.isSuccess()) {
                throw GmailApiException(response.status.value, "Token refresh failed (${response.status.value}).")
            }
            val token: TokenResponse = response.body()
            val updated = account.copy(
                accessToken = token.accessToken,
                expiresAtEpochMs = nowMs + token.expiresIn * 1000L,
                refreshToken = token.refreshToken ?: account.refreshToken
            )
            cryptoStore.saveAccount(updated)
            updated
        }
    }

    suspend fun fetchMessageList(
        account: AccountTokenRecord,
        labelIds: List<String> = listOf("INBOX"),
        maxResults: Int = 30
    ): MessageListResponse {
        val fresh = refreshIfNeeded(account)
        val response = http.get("https://gmail.googleapis.com/gmail/v1/users/me/messages") {
            bearerAuth(fresh.accessToken)
            labelIds.forEach { parameter("labelIds", it) }
            parameter("maxResults", maxResults)
            parameter("fields", "nextPageToken,messages(id,threadId)")
        }
        if (!response.status.isSuccess()) {
            throw GmailApiException(response.status.value, "Message list failed (${response.status.value}).")
        }
        return response.body()
    }

    suspend fun fetchHistoryDelta(account: AccountTokenRecord, startHistoryId: String): HistoryListResponse {
        val fresh = refreshIfNeeded(account)
        val response = http.get("https://gmail.googleapis.com/gmail/v1/users/me/history") {
            bearerAuth(fresh.accessToken)
            parameter("startHistoryId", startHistoryId)
            parameter("historyTypes", "messageAdded")
            parameter("fields", "historyId,history(id,messagesAdded/message(id,threadId))")
        }
        if (!response.status.isSuccess()) {
            throw GmailApiException(response.status.value, "History delta failed (${response.status.value}).")
        }
        return response.body()
    }

    suspend fun fetchMessageMetadata(account: AccountTokenRecord, messageId: String): MessageMetadataResponse {
        val fresh = refreshIfNeeded(account)
        val response = http.get("https://gmail.googleapis.com/gmail/v1/users/me/messages/$messageId") {
            bearerAuth(fresh.accessToken)
            parameter("format", "metadata")
            parameter("metadataHeaders", "From")
            parameter("metadataHeaders", "Subject")
            parameter("metadataHeaders", "Date")
            parameter("metadataHeaders", "Authentication-Results")
            parameter("fields", "id,threadId,labelIds,snippet,internalDate,payload/headers")
        }
        if (!response.status.isSuccess()) {
            throw GmailApiException(response.status.value, "Metadata fetch failed (${response.status.value}).")
        }
        return response.body()
    }

    suspend fun fetchMessageRawHtml(account: AccountTokenRecord, messageId: String): String {
        val fresh = refreshIfNeeded(account)
        val response = http.get("https://gmail.googleapis.com/gmail/v1/users/me/messages/$messageId") {
            bearerAuth(fresh.accessToken)
            parameter("format", "full")
            parameter("fields", "id,threadId,payload(mimeType,body/data,parts(mimeType,body/data,parts(mimeType,body/data)))")
        }
        if (!response.status.isSuccess()) {
            throw GmailApiException(response.status.value, "Message body fetch failed (${response.status.value}).")
        }
        val full: MessageFullResponse = response.body()
        val htmlData = findMimeData(full.payload, "text/html")
        if (htmlData != null) {
            return decodeBase64Url(htmlData)
        }
        val plainData = findMimeData(full.payload, "text/plain")
        return if (plainData != null) {
            val escaped = decodeBase64Url(plainData)
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
            "<pre style=\"white-space:pre-wrap;font-family:inherit;\">$escaped</pre>"
        } else {
            "<p>(Empty message body)</p>"
        }
    }

    private fun findMimeData(part: MessageMimePart?, targetMime: String): String? {
        if (part == null) return null
        if (part.mimeType.equals(targetMime, ignoreCase = true) && !part.body?.data.isNullOrBlank()) {
            return part.body?.data
        }
        for (child in part.parts) {
            val found = findMimeData(child, targetMime)
            if (found != null) return found
        }
        return null
    }

    private fun decodeBase64Url(raw: String): String {
        val padded = raw.replace('-', '+').replace('_', '/').let {
            val mod = it.length % 4
            if (mod == 0) it else it + "=".repeat(4 - mod)
        }
        return String(Base64.getDecoder().decode(padded), Charsets.UTF_8)
    }
}
