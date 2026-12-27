package com.fearmikey.garage.data.remote.gdrive

import com.fearmikey.garage.data.repository.GoogleDriveBackupRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class GoogleDriveBackupTest {

    @Test
    fun `PKCE code challenge matches RFC 7636 test vector`() {
        // RFC 7636 Appendix B test vector
        val verifier = "dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"
        val expectedChallenge = "E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM"
        assertEquals(expectedChallenge, GoogleDriveOAuthSpec.computeCodeChallenge(verifier))
    }

    @Test
    fun `generated code verifier satisfies RFC 7636 length and alphabet`() {
        val verifier = GoogleDriveOAuthSpec.generateCodeVerifier()
        assertTrue("Verifier must be 43..128 chars", verifier.length in 43..128)
        assertTrue(verifier.matches(Regex("[A-Za-z0-9\\-._~]+")))
    }

    @Test
    fun `authorization URL includes required offline PKCE and drive file scope params`() {
        val url = GoogleDriveOAuthSpec.buildAuthorizationUrl(
            clientId = "12345.apps.googleusercontent.com",
            redirectUri = "http://127.0.0.1:42424/callback",
            codeChallenge = "abc123challenge",
            state = "stateXYZ",
        )
        assertTrue(url.startsWith(GoogleDriveOAuthSpec.AUTH_ENDPOINT))
        assertTrue(url.contains("client_id=12345.apps.googleusercontent.com"))
        assertTrue(url.contains("code_challenge=abc123challenge"))
        assertTrue(url.contains("code_challenge_method=S256"))
        assertTrue(url.contains("access_type=offline"))
        assertTrue(url.contains("prompt=consent"))
        assertTrue(url.contains("state=stateXYZ"))
        assertTrue(url.contains("drive.file"))
    }

    @Test
    fun `callback parser accepts matching state and returns code`() {
        val result = GoogleDriveOAuthSpec.parseCallbackRequestLine(
            requestLine = "GET /callback?state=ok-state&code=4%2F0AtestCode&scope=email HTTP/1.1",
            expectedState = "ok-state",
        )
        assertEquals(GoogleDriveOAuthSpec.CallbackResult.Authorized("4/0AtestCode"), result)
    }

    @Test
    fun `callback parser rejects state mismatch`() {
        val result = GoogleDriveOAuthSpec.parseCallbackRequestLine(
            requestLine = "GET /callback?state=wrong&code=abc HTTP/1.1",
            expectedState = "expected",
        )
        assertTrue(result is GoogleDriveOAuthSpec.CallbackResult.Error)
    }

    @Test
    fun `callback parser handles user denial error`() {
        val result = GoogleDriveOAuthSpec.parseCallbackRequestLine(
            requestLine = "GET /callback?error=access_denied&state=s1 HTTP/1.1",
            expectedState = "s1",
        )
        assertTrue(result is GoogleDriveOAuthSpec.CallbackResult.Error)
        assertTrue((result as GoogleDriveOAuthSpec.CallbackResult.Error).message.contains("access_denied"))
    }

    @Test
    fun `Drive files list parser extracts file metadata and ISO timestamp`() {
        val json = """
            {
              "files": [
                {
                  "id": "file_abc_123",
                  "name": "garage-backup.zip",
                  "modifiedTime": "2026-12-27T12:30:00.000Z",
                  "size": "245760"
                }
              ]
            }
        """.trimIndent()
        val parsed = GoogleDriveBackupRepository.parseFirstBackupFile(json)
        assertNotNull(parsed)
        assertEquals("file_abc_123", parsed!!.fileId)
        assertEquals("garage-backup.zip", parsed.name)
        assertEquals(Instant.parse("2026-12-27T12:30:00.000Z").toEpochMilli(), parsed.modifiedTimeMs)
        assertEquals(245_760L, parsed.sizeBytes)
    }

    @Test
    fun `Drive files list parser returns null for empty list`() {
        assertNull(GoogleDriveBackupRepository.parseFirstBackupFile("""{"files": []}"""))
    }
}
