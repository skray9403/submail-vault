package com.submail.vault.core.auth

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.result.ActivityResultLauncher
import androidx.browser.auth.AuthTabIntent
import androidx.browser.customtabs.CustomTabsClient

object AuthTabLauncher {
    fun buildIntent(context: Context, preferEphemeral: Boolean = true): AuthTabIntent {
        val builder = AuthTabIntent.Builder()
        if (preferEphemeral) {
            runCatching { builder.setEphemeralBrowsingEnabled(true) }
        }
        return builder.build()
    }

    fun isChromeAuthTabLikelyAvailable(context: Context): Boolean =
        CustomTabsClient.getPackageName(context, listOf("com.android.chrome")) != null

    fun launch(intent: AuthTabIntent, launcher: ActivityResultLauncher<Intent>, authUrl: String, redirectScheme: String) {
        intent.launch(launcher, Uri.parse(authUrl), redirectScheme)
    }
}
