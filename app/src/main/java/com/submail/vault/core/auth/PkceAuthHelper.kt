package com.submail.vault.core.auth

import android.net.Uri
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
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

        val params = linkedMapOf(
            "client_id" to clientId,
            "redirect_uri" to redirectUri,
            "response_type" to "code",
            "scope" to scope,
            "code_challenge" to codeChallenge,
            "code_challenge_method" to "S256",
            "state" to state,
            "access_type" to "offline",
            "prompt" to "consent"
        )
        if (!loginHint.isNullOrBlank()) {
            params["login_hint"] = loginHint
        }

        val query = params.entries.joinToString("&") { (k, v) ->
            "${URLEncoder.encode(k, "UTF-8")}=${URLEncoder.encode(v, "UTF-8")}"
        }

        return PkceRequest("$AUTH_ENDPOINT?$query", codeVerifier, codeChallenge, state, redirectUri)
    }

    fun extractValidatedCode(callbackUri: Uri, expectedState: String): String =
        extractValidatedCode(callbackUri.toString(), expectedState)

    fun extractValidatedCode(callbackUrl: String, expectedState: String): String {
        val rawQuery = URI(callbackUrl).rawQuery.orEmpty()
        val params = rawQuery
            .split("&")
            .filter { it.isNotEmpty() }
            .associate { pair ->
                val idx = pair.indexOf('=')
                if (idx >= 0) {
                    URLDecoder.decode(pair.substring(0, idx), "UTF-8") to
                        URLDecoder.decode(pair.substring(idx + 1), "UTF-8")
                } else {
                    URLDecoder.decode(pair, "UTF-8") to ""
                }
            }

        val error = params["error"]
        require(error == null) { "OAuth authorization failed: $error" }
        val returnedState = params["state"]
        require(returnedState != null && returnedState == expectedState) {
            "OAuth state mismatch — possible CSRF/interception."
        }
        return params["code"]?.takeIf { it.isNotBlank() }
            ?: throw IllegalArgumentException("Missing authorization code in redirect URI.")
    }

    private fun base64Url(bytes: ByteArray): String =
        Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
}
