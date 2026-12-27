package com.github.bumblebee202111.doubean.core.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FrodoApiConfigTest {

    @Test
    fun signRequest_isDeterministicAndChangesWhenAccessTokenRotates() {
        val anonSig1 = FrodoApiConfig.signRequest(
            method = "GET",
            encodedPath = "/api/v2/movie/modules",
            accessToken = null,
            timestampSeconds = 1_700_000_000L,
        )
        val anonSig2 = FrodoApiConfig.signRequest(
            method = "GET",
            encodedPath = "/api/v2/movie/modules/",
            accessToken = null,
            timestampSeconds = 1_700_000_000L,
        )
        assertEquals("Trailing slash should normalize identically", anonSig1, anonSig2)
        assertTrue(anonSig1.isNotBlank())

        val oldTokenSig = FrodoApiConfig.signRequest(
            method = "GET",
            encodedPath = "/api/v2/movie/modules",
            accessToken = "old_token",
            timestampSeconds = 1_700_000_000L,
        )
        val newTokenSig = FrodoApiConfig.signRequest(
            method = "GET",
            encodedPath = "/api/v2/movie/modules",
            accessToken = "new_token",
            timestampSeconds = 1_700_000_000L,
        )
        assertNotEquals(anonSig1, oldTokenSig)
        assertNotEquals("Rotated access token must produce a new _sig", oldTokenSig, newTokenSig)
    }
}
