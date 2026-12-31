package com.submail.vault.core.security

import org.jsoup.Jsoup
import org.jsoup.safety.Safelist

data class SanitizedEmail(
    val htmlDocument: String,
    val blockedRemoteImageCount: Int
)

object EmailHtmlSanitizer {
    private val emailSafelist: Safelist = Safelist.relaxed()
        .addAttributes(":all", "style")
        .addProtocols("a", "href", "http", "https", "mailto")
        .addProtocols("img", "src", "data", "http", "https")
        .removeTags("script", "iframe", "object", "embed", "form", "input", "button", "svg")

    fun sanitize(rawHtml: String, allowRemoteImages: Boolean = false, darkMode: Boolean = true): SanitizedEmail {
        val parsed = Jsoup.parseBodyFragment(rawHtml)
        var blockedImages = 0

        if (!allowRemoteImages) {
            parsed.select("img[src]").forEach { img ->
                val src = img.attr("src").trim()
                if (src.startsWith("http://", ignoreCase = true) || src.startsWith("https://", ignoreCase = true)) {
                    blockedImages++
                    img.removeAttr("src")
                    img.attr("alt", img.attr("alt").ifBlank { "[Remote image blocked]" })
                }
            }
        }

        val cleanBody = Jsoup.clean(parsed.body().html(), emailSafelist)
        val imgPolicy = if (allowRemoteImages) "img-src data: https:;" else "img-src data:;"
        val csp = "default-src 'none'; style-src 'unsafe-inline'; $imgPolicy"
        val bg = if (darkMode) "#0E1013" else "#F7F8FA"
        val fg = if (darkMode) "#F3F4F6" else "#111827"
        val link = if (darkMode) "#5EEAD4" else "#0F766E"

        val wrappedDoc = """
            <!doctype html>
            <html>
            <head>
              <meta charset="utf-8" />
              <meta name="viewport" content="width=device-width, initial-scale=1" />
              <meta http-equiv="Content-Security-Policy" content="$csp" />
              <style>
                body { margin: 0; padding: 12px 16px; background: $bg; color: $fg; font-family: -apple-system, Roboto, sans-serif; font-size: 15px; line-height: 1.53; word-wrap: break-word; overflow-wrap: anywhere; }
                a { color: $link; }
                img { max-width: 100%; height: auto; border-radius: 6px; }
                blockquote { border-left: 2px solid $link; margin: 8px 0; padding-left: 12px; opacity: 0.85; }
              </style>
            </head>
            <body>$cleanBody</body>
            </html>
        """.trimIndent()

        return SanitizedEmail(wrappedDoc, blockedImages)
    }
}
