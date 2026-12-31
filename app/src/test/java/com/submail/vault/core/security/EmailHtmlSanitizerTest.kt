package com.submail.vault.core.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EmailHtmlSanitizerTest {
    @Test
    fun stripsScriptsAndBlocksRemoteImages() {
        val raw = "<div>Hello<script>alert('xss')</script></div><iframe src=\"https://evil.example\"></iframe><img src=\"https://tracker.example/pixel.png\" /><p onclick=\"steal()\">Safe text</p>"
        val result = EmailHtmlSanitizer.sanitize(raw, allowRemoteImages = false, darkMode = true)
        assertEquals(1, result.blockedRemoteImageCount)
        assertFalse(result.htmlDocument.contains("<script", ignoreCase = true))
        assertFalse(result.htmlDocument.contains("<iframe", ignoreCase = true))
        assertFalse(result.htmlDocument.contains("onclick=", ignoreCase = true))
        assertFalse(result.htmlDocument.contains("tracker.example/pixel.png"))
        assertTrue(result.htmlDocument.contains("Safe text"))
        assertTrue(result.htmlDocument.contains("default-src 'none'"))
    }
}
