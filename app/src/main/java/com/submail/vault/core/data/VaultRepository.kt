package com.submail.vault.core.data

import android.net.Uri
import com.submail.vault.core.auth.PkceAuthHelper
import com.submail.vault.core.auth.PkceRequest
import com.submail.vault.core.network.GmailApiClient
import com.submail.vault.core.network.GmailApiException
import com.submail.vault.core.network.MessageMetadataResponse
import com.submail.vault.core.security.AccountTokenRecord
import com.submail.vault.core.security.EmailHtmlSanitizer
import com.submail.vault.core.security.SanitizedEmail
import com.submail.vault.core.security.VaultCryptoStore
import com.submail.vault.core.security.VaultLockMode
import kotlinx.coroutines.flow.Flow
import java.util.UUID

class VaultRepository(
    private val clientId: String,
    private val redirectUri: String,
    private val cryptoStore: VaultCryptoStore,
    private val database: VaultDatabase,
    private val api: GmailApiClient
) {
    private var pendingPkce: PkceRequest? = null

    fun observeSecrets() = cryptoStore.observeSecrets()

    fun observeThreads(accountId: String, label: String): Flow<List<ThreadEntity>> =
        database.threadDao().observeThreads(accountId, label)

    fun startSignIn(loginHint: String? = null): PkceRequest {
        val req = PkceAuthHelper.createAuthorizationRequest(
            clientId = clientId,
            redirectUri = redirectUri,
            loginHint = loginHint
        )
        pendingPkce = req
        return req
    }

    suspend fun handleAuthCallback(callbackUri: Uri): AccountTokenRecord {
        val pkce = pendingPkce ?: error("No pending OAuth sign-in request.")
        pendingPkce = null
        val code = PkceAuthHelper.extractValidatedCode(callbackUri, pkce.state)
        val tokens = api.exchangeCodeForTokens(
            code = code,
            codeVerifier = pkce.codeVerifier,
            redirectUri = pkce.redirectUri
        )
        val profile = api.fetchUserProfile(tokens.accessToken)
        val record = AccountTokenRecord(
            accountId = profile.emailAddress.lowercase(),
            email = profile.emailAddress,
            accessToken = tokens.accessToken,
            refreshToken = tokens.refreshToken
                ?: error("Missing refresh_token. Re-consent with offline access enabled."),
            expiresAtEpochMs = System.currentTimeMillis() + tokens.expiresIn * 1000L,
            historyId = profile.historyId
        )
        cryptoStore.saveAccount(record)
        return record
    }

    suspend fun syncAccount(account: AccountTokenRecord, label: String = "INBOX"): Int {
        var latestHistoryId = account.historyId
        val messageIds: List<String> = if (!account.historyId.isNullOrBlank()) {
            try {
                val delta = api.fetchHistoryDelta(account, account.historyId)
                latestHistoryId = delta.historyId ?: latestHistoryId
                delta.history.flatMap { entry -> entry.messagesAdded.map { it.message.id } }.distinct()
            } catch (e: GmailApiException) {
                if (e.statusCode == 404) {
                    val freshList = api.fetchMessageList(account, listOf(label), maxResults = 30)
                    freshList.messages.map { it.id }
                } else {
                    throw e
                }
            }
        } else {
            val freshList = api.fetchMessageList(account, listOf(label), maxResults = 30)
            freshList.messages.map { it.id }
        }

        if (messageIds.isNotEmpty()) {
            val entities = messageIds.map { msgId ->
                val meta = api.fetchMessageMetadata(account, msgId)
                meta.toThreadEntity(account.accountId)
            }
            database.threadDao().upsertAll(entities)
        }

        if (latestHistoryId != account.historyId) {
            cryptoStore.saveAccount(account.copy(historyId = latestHistoryId))
        }
        return messageIds.size
    }

    suspend fun loadSanitizedEmail(
        account: AccountTokenRecord,
        thread: ThreadEntity,
        allowRemoteImages: Boolean,
        darkMode: Boolean
    ): SanitizedEmail {
        val rawHtml = thread.cachedHtmlBody ?: api.fetchMessageRawHtml(account, thread.threadId).also { body ->
            database.threadDao().upsertAll(listOf(thread.copy(cachedHtmlBody = body)))
        }
        return EmailHtmlSanitizer.sanitize(
            rawHtml = rawHtml,
            allowRemoteImages = allowRemoteImages,
            darkMode = darkMode
        )
    }

    suspend fun removeAccount(accountId: String) {
        database.threadDao().wipeAccount(accountId)
        cryptoStore.removeAccount(accountId)
    }

    suspend fun updateLockMode(mode: VaultLockMode, graceMinutes: Int = 5) {
        cryptoStore.updateLockSettings(mode, graceMinutes)
    }

    private fun MessageMetadataResponse.toThreadEntity(accountId: String): ThreadEntity {
        val headers = payload?.headers.orEmpty()
        fun header(name: String) = headers.firstOrNull { it.name.equals(name, ignoreCase = true) }?.value.orEmpty()
        val authResults = header("Authentication-Results").lowercase()
        val authStatus = when {
            "dkim=pass" in authResults && "spf=pass" in authResults -> "VERIFIED"
            "dkim=fail" in authResults || "spf=fail" in authResults -> "WARN"
            else -> "UNVERIFIED"
        }
        return ThreadEntity(
            accountId = accountId,
            threadId = id,
            sender = header("From").ifBlank { "Unknown sender" },
            subject = header("Subject").ifBlank { "(No subject)" },
            snippet = snippet,
            internalDateMs = internalDate.toLongOrNull() ?: 0L,
            isUnread = labelIds.contains("UNREAD"),
            labelIdsCsv = labelIds.joinToString(","),
            authStatus = authStatus
        )
    }
}
