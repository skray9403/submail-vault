package com.submail.vault.core.auth

import android.net.Uri
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class PkceAuthHelperTest {
    @Test
    fun createsUniqueVerifierAndS256Challenge() {
        val r1 = PkceAuthHelper.createAuthorizationRequest("client-1", "com.submail.vault:/oauth2redirect")
        val r2 = PkceAuthHelper.createAuthorizationRequest("client-1", "com.submail.vault:/oauth2redirect")
        assertNotEquals(r1.codeVerifier, r2.codeVerifier)
        assertNotEquals(r1.state, r2.state)
        assertEquals(43, r1.codeVerifier.length)
        assertEquals(43, r1.codeChallenge.length)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsStateMismatch() {
        val uri = Uri.parse("com.submail.vault:/oauth2redirect?code=abc&state=wrong")
        PkceAuthHelper.extractValidatedCode(uri, expectedState = "expected")
    }
}
