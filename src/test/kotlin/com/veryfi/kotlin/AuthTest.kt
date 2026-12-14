package com.veryfi.kotlin

import com.veryfi.kotlin.documents.getDocument
import org.junit.jupiter.api.Assertions
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.mockito.ArgumentCaptor
import org.mockito.ArgumentMatchers.any
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.net.http.HttpResponse.BodyHandler

/**
 * Verifies Authorization header selection: legacy `apikey` vs client-scoped Bearer keys.
 */
class AuthTest {

    /** Sends one request through a mocked [HttpClient] and returns the request that was sent. */
    @Suppress("UNCHECKED_CAST")
    private fun sentRequest(client: Client): HttpRequest {
        val httpClient = mock(HttpClient::class.java)
        val httpResponse = mock(HttpResponse::class.java) as HttpResponse<String>
        `when`(httpClient.send(any(HttpRequest::class.java), any<BodyHandler<String>>())).thenReturn(httpResponse)
        `when`(httpResponse.statusCode()).thenReturn(200)
        `when`(httpResponse.body()).thenReturn("{}")
        client.setHttpClient(httpClient)
        client.getDocument("1")
        val captor = ArgumentCaptor.forClass(HttpRequest::class.java)
        verify(httpClient).send(captor.capture(), any<BodyHandler<String>>())
        return captor.value
    }

    private fun authorization(client: Client): String =
        sentRequest(client).headers().firstValue(Constants.AUTHORIZATION).get()

    @Test
    fun legacyKeyUsesApikeyHeader() {
        val client = VeryfiClientFactory.createClient("cid", "user", "legacykey")
        Assertions.assertEquals("apikey user:legacykey", authorization(client))
    }

    @Test
    fun bearerKeyUsesBearerHeaderWithoutUsername() {
        val client = VeryfiClientFactory.createClient("cid", apiKey = "vrfk_abc123")
        Assertions.assertEquals("Bearer vrfk_abc123", authorization(client))
    }

    @Test
    fun bearerKeyIgnoresUsername() {
        val client = VeryfiClientFactory.createClient("cid", "user", "vrfk_xyz")
        Assertions.assertEquals("Bearer vrfk_xyz", authorization(client))
    }

    @Test
    fun prefixMustBeAtStart() {
        // `vrfk_` must be an exact prefix; a key that merely contains it is a legacy key.
        val client = VeryfiClientFactory.createClient("cid", "user", "xvrfk_abc")
        Assertions.assertEquals("apikey user:xvrfk_abc", authorization(client))
    }

    @Test
    fun bearerKeyStillSendsClientId() {
        val request = sentRequest(VeryfiClientFactory.createClient("cid-123", apiKey = "vrfk_abc123"))
        Assertions.assertEquals("cid-123", request.headers().firstValue(Constants.CLIENT_ID).get())
    }

    @Test
    fun legacyKeyRequiresUsername() {
        assertThrows<IllegalArgumentException> {
            VeryfiClientFactory.createClient("cid", apiKey = "legacykey")
        }
        assertThrows<IllegalArgumentException> {
            VeryfiClientFactory.createClient("cid", apiKey = "xvrfk_abc")
        }
    }

    @Test
    fun bearerKeyRejectedOnNonV8() {
        val error = assertThrows<IllegalArgumentException> {
            VeryfiClientFactory.createClient("cid", apiKey = "vrfk_abc123", apiVersion = 7)
        }
        Assertions.assertEquals("Client-scoped (vrfk_) API keys only work with API v8 (got v7)", error.message)
    }

    @Test
    fun bearerKeyWorksOnV8() {
        val client = VeryfiClientFactory.createClient("cid", apiKey = "vrfk_abc123", apiVersion = 8)
        val request = sentRequest(client)
        Assertions.assertEquals("Bearer vrfk_abc123", request.headers().firstValue(Constants.AUTHORIZATION).get())
        Assertions.assertTrue(request.uri().path.startsWith("/api/v8/partner/"))
    }

    @Test
    fun legacyKeyStillWorksOnV7() {
        val client = VeryfiClientFactory.createClient("cid", "user", "legacykey", 7)
        val request = sentRequest(client)
        Assertions.assertEquals("apikey user:legacykey", request.headers().firstValue(Constants.AUTHORIZATION).get())
        Assertions.assertTrue(request.uri().path.startsWith("/api/v7/partner/"))
    }
}
