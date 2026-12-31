package com.submail.vault.core.auth

import android.net.Uri
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

data class PkceRequest(
    val authorizationUrl: String,
    val codeVerifier: String,
    val codeChallenge: String,
    val state: String,
    val redirectUri: String
)

object PkceAuthHelper {
    private const val AUTH_ENDPOINT = "https://accounts.google.com/o/oauth2/v2/auth"
    const val TOKEN_ENDPOINT = "https://oauth2.googleapis.com/token"
    private const val DEFAULT_SCOPE = "openid email https://www.googleapis.com/auth/gmail.modify"
    private val random = SecureRandom()

    fun createAuthorizationRequest(
        clientId: String,
        redirectUri: String,
        scope: String = DEFAULT_SCOPE,
        loginHint: String? = null
    ): PkceRequest {
        val codeVerifier = base64Url(ByteArray(32).also { random.nextBytes(it) })
        val codeChallenge = base64Url(
            MessageDigest.getInstance("SHA-256").digest(codeVerifier.toByteArray(Charsets.US_ASCII))
        )
        val state = base64Url(ByteArray(24).also { random.nextBytes(it) })

        val uriBuilder = Uri.parse(AUTH_ENDPOINT).buildUpon()
            .appendQueryParameter("client_id", clientId)
            .appendQueryParameter("redirect_uri", redirectUri)
            .appendQueryParameter("response_type", "code")
            .appendQueryParameter("scope", scope)
            .appendQueryParameter("code_challenge", codeChallenge)
            .appendQueryParameter("code_challenge_method", "S256")
            .appendQueryParameter("state", state)
            .appendQueryParameter("access_type", "offline")
            .appendQueryParameter("prompt", "consent")

        if (!loginHint.isNullOrBlank()) {
            uriBuilder.appendQueryParameter("login_hint", loginHint)
        }

        return PkceRequest(uriBuilder.build().toString(), codeVerifier, codeChallenge, state, redirectUri)
    }

    fun extractValidatedCode(callbackUri: Uri, expectedState: String): String {
        val error = callbackUri.getQueryParameter("error")
        require(error == null) { "OAuth authorization failed: $error" }
        val returnedState = callbackUri.getQueryParameter("state")
        require(returnedState != null && returnedState == expectedState) {
            "OAuth state mismatch — possible CSRF/interception."
        }
        return callbackUri.getQueryParameter("code")?.takeIf { it.isNotBlank() }
            ?: throw IllegalArgumentException("Missing authorization code in redirect URI.")
    }

    private fun base64Url(bytes: ByteArray): String =
        Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
}
