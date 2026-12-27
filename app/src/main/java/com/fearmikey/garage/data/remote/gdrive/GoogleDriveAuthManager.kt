package com.fearmikey.garage.data.remote.gdrive

import com.fearmikey.garage.data.local.GoogleDrivePreferencesManager
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.ServerSocket
import java.net.SocketTimeoutException
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/** Pure OAuth 2.0 + PKCE helpers for Google Drive (100% FOSS, no Google Play Services). */
object GoogleDriveOAuthSpec {

    const val AUTH_ENDPOINT = "https://accounts.google.com/o/oauth2/v2/auth"
    const val TOKEN_ENDPOINT = "https://oauth2.googleapis.com/token"
    const val USERINFO_ENDPOINT = "https://www.googleapis.com/oauth2/v2/userinfo"
    const val REVOKE_ENDPOINT = "https://oauth2.googleapis.com/revoke"
    const val CALLBACK_PATH = "/callback"
    const val RETURN_DEEP_LINK = "mygaragefleet://gdrive-auth-complete"

    /** Minimal Drive scope: only accesses files/folders created by this app, plus email for display. */
    const val SCOPES = "https://www.googleapis.com/auth/drive.file https://www.googleapis.com/auth/userinfo.email"

    sealed interface CallbackResult {
        data class Authorized(val code: String) : CallbackResult
        data class Error(val message: String) : CallbackResult
    }

    fun generateCodeVerifier(): String {
        val bytes = ByteArray(48)
        SecureRandom().nextBytes(bytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }

    fun computeCodeChallenge(verifier: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII))
        return Base64.getUrlEncoder().withoutPadding().encodeToString(digest)
    }

    fun generateState(): String {
        val bytes = ByteArray(24)
        SecureRandom().nextBytes(bytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }

    fun buildAuthorizationUrl(
        clientId: String,
        redirectUri: String,
        codeChallenge: String,
        state: String,
    ): String {
        val params = linkedMapOf(
            "client_id" to clientId.trim(),
            "redirect_uri" to redirectUri,
            "response_type" to "code",
            "scope" to SCOPES,
            "code_challenge" to codeChallenge,
            "code_challenge_method" to "S256",
            "state" to state,
            "access_type" to "offline",
            "prompt" to "consent",
        )
        val query = params.entries.joinToString("&") { (k, v) ->
            "${URLEncoder.encode(k, "UTF-8")}=${URLEncoder.encode(v, "UTF-8")}"
        }
        return "$AUTH_ENDPOINT?$query"
    }

    /**
     * Parses the HTTP request line returned to the loopback socket
     * (e.g. `GET /callback?code=...&state=... HTTP/1.1`).
     */
    fun parseCallbackRequestLine(requestLine: String?, expectedState: String): CallbackResult {
        if (requestLine.isNullOrBlank()) {
            return CallbackResult.Error("Empty OAuth callback received")
        }
        val parts = requestLine.split(" ")
        if (parts.size < 2) {
            return CallbackResult.Error("Malformed OAuth callback")
        }
        val target = parts[1]
        val query = target.substringAfter("?", missingDelimiterValue = "")
        if (query.isBlank()) {
            return CallbackResult.Error("Missing OAuth response parameters")
        }

        val params = mutableMapOf<String, String>()
        for (pair in query.split("&")) {
            val idx = pair.indexOf('=')
            if (idx > 0) {
                val key = URLDecoder.decode(pair.substring(0, idx), "UTF-8")
                val value = URLDecoder.decode(pair.substring(idx + 1), "UTF-8")
                params[key] = value
            }
        }

        val error = params["error"]
        if (!error.isNullOrBlank()) {
            val detail = params["error_description"]?.takeIf { it.isNotBlank() }
            return CallbackResult.Error(detail ?: "Google sign-in declined ($error)")
        }

        val state = params["state"]
        if (state != expectedState) {
            return CallbackResult.Error("OAuth state mismatch — please try signing in again")
        }

        val code = params["code"]
        if (code.isNullOrBlank()) {
            return CallbackResult.Error("Authorization code missing in Google response")
        }
        return CallbackResult.Authorized(code)
    }

    internal fun buildCallbackHtml(success: Boolean, message: String): String {
        val title = if (success) "Connected to Google Drive" else "Google Sign-In Failed"
        val accent = if (success) "#1B6E4A" else "#B3261E"
        val escaped = message
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
        val redirectMeta = if (success) {
            """<meta http-equiv="refresh" content="1;url=$RETURN_DEEP_LINK" />"""
        } else {
            ""
        }
        return """
            <!DOCTYPE html>
            <html lang="en">
            <head>
              <meta charset="utf-8" />
              <meta name="viewport" content="width=device-width,initial-scale=1" />
              $redirectMeta
              <title>$title</title>
              <style>
                body { font-family: system-ui, -apple-system, sans-serif; margin: 0; padding: 32px 20px; background: #F6F8FA; color: #1C1B1F; display: flex; align-items: center; justify-content: center; min-height: 90vh; }
                .card { background: #FFF; border-radius: 24px; padding: 28px 24px; max-width: 380px; width: 100%; box-shadow: 0 4px 20px rgba(0,0,0,0.08); text-align: center; }
                h1 { font-size: 20px; margin: 0 0 12px; color: $accent; }
                p { font-size: 15px; line-height: 1.5; color: #49454F; margin: 0 0 22px; }
                a.btn { display: inline-block; background: $accent; color: #FFF; text-decoration: none; padding: 12px 24px; border-radius: 999px; font-weight: 600; font-size: 15px; }
              </style>
            </head>
            <body>
              <div class="card">
                <h1>$title</h1>
                <p>$escaped</p>
                <a class="btn" href="$RETURN_DEEP_LINK">Return to My Garage Fleet</a>
              </div>
            </body>
            </html>
        """.trimIndent()
    }
}

sealed interface GoogleDriveAuthResult {
    data class Success(val email: String) : GoogleDriveAuthResult
    data class Failure(val message: String, val retryable: Boolean = false) : GoogleDriveAuthResult
}

sealed interface AccessTokenResult {
    data class Token(val accessToken: String) : AccessTokenResult
    data class Failure(val message: String, val retryable: Boolean) : AccessTokenResult
}

/**
 * Handles 100% FOSS OAuth 2.0 + PKCE sign-in and token refresh for Google Drive using
 * Google's Desktop-app loopback redirect flow (`http://127.0.0.1:<port>/callback`).
 */
@Singleton
open class GoogleDriveAuthManager @Inject constructor(
    private val preferences: GoogleDrivePreferencesManager,
    baseClient: OkHttpClient,
) {

    private val client = baseClient.newBuilder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    private val refreshMutex = Mutex()

    /**
     * Starts a temporary loopback HTTP server, invokes [openBrowser] with the Google consent URL,
     * waits up to 3 minutes for the redirect, exchanges the code for tokens, and stores the session.
     */
    open suspend fun signIn(
        clientId: String,
        clientSecret: String,
        openBrowser: (authUrl: String) -> Unit,
    ): GoogleDriveAuthResult = withContext(Dispatchers.IO) {
        val trimmedId = clientId.trim()
        val trimmedSecret = clientSecret.trim()
        if (trimmedId.isBlank()) {
            return@withContext GoogleDriveAuthResult.Failure("Please enter your Google OAuth Client ID")
        }

        preferences.saveOAuthClient(trimmedId, trimmedSecret)

        val verifier = GoogleDriveOAuthSpec.generateCodeVerifier()
        val challenge = GoogleDriveOAuthSpec.computeCodeChallenge(verifier)
        val state = GoogleDriveOAuthSpec.generateState()

        val serverSocket = try {
            ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")).apply {
                reuseAddress = true
                soTimeout = AUTH_TIMEOUT_MS
            }
        } catch (e: Exception) {
            return@withContext GoogleDriveAuthResult.Failure("Could not start local sign-in listener: ${e.message}")
        }

        try {
            val redirectUri = "http://127.0.0.1:${serverSocket.localPort}${GoogleDriveOAuthSpec.CALLBACK_PATH}"
            val authUrl = GoogleDriveOAuthSpec.buildAuthorizationUrl(
                clientId = trimmedId,
                redirectUri = redirectUri,
                codeChallenge = challenge,
                state = state,
            )

            withContext(Dispatchers.Main) {
                openBrowser(authUrl)
            }

            // Wait for the browser callback (skip favicon/preflight requests that don't target /callback).
            val callbackResult = awaitOAuthCallback(serverSocket, state)
            when (callbackResult) {
                is GoogleDriveOAuthSpec.CallbackResult.Error -> {
                    GoogleDriveAuthResult.Failure(callbackResult.message)
                }
                is GoogleDriveOAuthSpec.CallbackResult.Authorized -> {
                    exchangeAuthorizationCode(
                        clientId = trimmedId,
                        clientSecret = trimmedSecret,
                        code = callbackResult.code,
                        codeVerifier = verifier,
                        redirectUri = redirectUri,
                    )
                }
            }
        } catch (_: SocketTimeoutException) {
            GoogleDriveAuthResult.Failure("Google sign-in timed out — please try again")
        } catch (e: Exception) {
            GoogleDriveAuthResult.Failure(e.message ?: "Google sign-in failed")
        } finally {
            runCatching { serverSocket.close() }
        }
    }

    private fun awaitOAuthCallback(
        serverSocket: ServerSocket,
        expectedState: String,
    ): GoogleDriveOAuthSpec.CallbackResult {
        val deadline = System.currentTimeMillis() + AUTH_TIMEOUT_MS
        while (true) {
            val remaining = (deadline - System.currentTimeMillis()).toInt()
            if (remaining <= 0) throw SocketTimeoutException("Sign-in timed out")
            serverSocket.soTimeout = remaining

            serverSocket.accept().use { socket ->
                socket.soTimeout = 10_000
                val reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.UTF_8))
                val requestLine = reader.readLine()
                // Drain remaining HTTP headers.
                while (true) {
                    val header = reader.readLine()
                    if (header.isNullOrEmpty()) break
                }

                // Ignore browser favicon or unrelated probes and keep waiting for /callback.
                if (requestLine != null && !requestLine.contains(GoogleDriveOAuthSpec.CALLBACK_PATH)) {
                    val notFound = "HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
                    socket.getOutputStream().write(notFound.toByteArray(Charsets.UTF_8))
                    socket.getOutputStream().flush()
                    continue
                }

                val parsed = GoogleDriveOAuthSpec.parseCallbackRequestLine(requestLine, expectedState)
                val html = when (parsed) {
                    is GoogleDriveOAuthSpec.CallbackResult.Authorized ->
                        GoogleDriveOAuthSpec.buildCallbackHtml(
                            success = true,
                            message = "Your Google Drive account is linked. Returning to My Garage Fleet…",
                        )
                    is GoogleDriveOAuthSpec.CallbackResult.Error ->
                        GoogleDriveOAuthSpec.buildCallbackHtml(
                            success = false,
                            message = parsed.message,
                        )
                }
                val bodyBytes = html.toByteArray(Charsets.UTF_8)
                val response = buildString {
                    append("HTTP/1.1 200 OK\r\n")
                    append("Content-Type: text/html; charset=utf-8\r\n")
                    append("Content-Length: ${bodyBytes.size}\r\n")
                    append("Connection: close\r\n\r\n")
                }
                socket.getOutputStream().write(response.toByteArray(Charsets.UTF_8))
                socket.getOutputStream().write(bodyBytes)
                socket.getOutputStream().flush()
                return parsed
            }
        }
    }

    private suspend fun exchangeAuthorizationCode(
        clientId: String,
        clientSecret: String,
        code: String,
        codeVerifier: String,
        redirectUri: String,
    ): GoogleDriveAuthResult {
        val formBuilder = FormBody.Builder()
            .add("client_id", clientId)
            .add("code", code)
            .add("code_verifier", codeVerifier)
            .add("grant_type", "authorization_code")
            .add("redirect_uri", redirectUri)
        if (clientSecret.isNotBlank()) {
            formBuilder.add("client_secret", clientSecret)
        }

        val request = Request.Builder()
            .url(GoogleDriveOAuthSpec.TOKEN_ENDPOINT)
            .post(formBuilder.build())
            .build()

        client.newCall(request).execute().use { response ->
            val raw = response.body.string()
            if (!response.isSuccessful) {
                val detail = extractOAuthError(raw) ?: "HTTP ${response.code}"
                return GoogleDriveAuthResult.Failure("Token exchange failed: $detail")
            }

            val json = JsonParser.parseString(raw).asJsonObject
            val accessToken = json.get("access_token")?.asString.orEmpty()
            val refreshToken = json.get("refresh_token")?.asString
            val expiresInSec = json.get("expires_in")?.asLong ?: 3600L

            if (accessToken.isBlank()) {
                return GoogleDriveAuthResult.Failure("Google did not return an access token")
            }

            val expiresAt = System.currentTimeMillis() + (expiresInSec * 1000L)
            preferences.saveTokens(accessToken, refreshToken, expiresAt)

            val email = fetchUserEmail(accessToken).ifBlank { "Google Account" }
            preferences.setAccountEmail(email)
            preferences.setConnected(true)
            preferences.setLastBackupError(null)
            return GoogleDriveAuthResult.Success(email)
        }
    }

    private fun fetchUserEmail(accessToken: String): String {
        return runCatching {
            val request = Request.Builder()
                .url(GoogleDriveOAuthSpec.USERINFO_ENDPOINT)
                .header("Authorization", "Bearer $accessToken")
                .get()
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@runCatching ""
                val raw = response.body.string()
                JsonParser.parseString(raw).asJsonObject.get("email")?.asString.orEmpty()
            }
        }.getOrDefault("")
    }

    /** Returns a valid Bearer access token, transparently refreshing with the stored refresh token when needed. */
    open suspend fun getValidAccessToken(): AccessTokenResult = refreshMutex.withLock {
        withContext(Dispatchers.IO) {
            val existing = preferences.getAccessToken()
            val expiry = preferences.getAccessTokenExpiryMs()
            if (!existing.isNullOrBlank() && System.currentTimeMillis() < expiry - TOKEN_EXPIRY_MARGIN_MS) {
                return@withContext AccessTokenResult.Token(existing)
            }

            val refreshToken = preferences.getRefreshToken()
            val clientId = preferences.getClientId()
            val clientSecret = preferences.getClientSecret()
            if (refreshToken.isNullOrBlank() || clientId.isBlank()) {
                return@withContext AccessTokenResult.Failure(
                    message = "Google Drive session expired — please sign in again",
                    retryable = false,
                )
            }

            try {
                val formBuilder = FormBody.Builder()
                    .add("client_id", clientId)
                    .add("refresh_token", refreshToken)
                    .add("grant_type", "refresh_token")
                if (clientSecret.isNotBlank()) {
                    formBuilder.add("client_secret", clientSecret)
                }

                val request = Request.Builder()
                    .url(GoogleDriveOAuthSpec.TOKEN_ENDPOINT)
                    .post(formBuilder.build())
                    .build()

                client.newCall(request).execute().use { response ->
                    val raw = response.body.string()
                    if (!response.isSuccessful) {
                        val detail = extractOAuthError(raw) ?: "HTTP ${response.code}"
                        val revoked = response.code == 400 || response.code == 401
                        return@withContext AccessTokenResult.Failure(
                            message = if (revoked) {
                                "Google sign-in expired ($detail) — please sign in again"
                            } else {
                                "Could not refresh Google token: $detail"
                            },
                            retryable = !revoked,
                        )
                    }

                    val json = JsonParser.parseString(raw).asJsonObject
                    val newAccessToken = json.get("access_token")?.asString.orEmpty()
                    val newRefreshToken = json.get("refresh_token")?.asString
                    val expiresInSec = json.get("expires_in")?.asLong ?: 3600L
                    if (newAccessToken.isBlank()) {
                        return@withContext AccessTokenResult.Failure("Empty access token returned", retryable = true)
                    }

                    preferences.saveTokens(
                        accessToken = newAccessToken,
                        refreshToken = newRefreshToken,
                        expiresAtEpochMs = System.currentTimeMillis() + (expiresInSec * 1000L),
                    )
                    AccessTokenResult.Token(newAccessToken)
                }
            } catch (e: Exception) {
                AccessTokenResult.Failure(
                    message = e.message ?: "Network error refreshing Google Drive token",
                    retryable = true,
                )
            }
        }
    }

    /** Revokes the current token (best-effort) and clears the local Google Drive session. */
    open suspend fun disconnect(clearOAuthClient: Boolean = false) = withContext(Dispatchers.IO) {
        val token = preferences.getRefreshToken() ?: preferences.getAccessToken()
        if (!token.isNullOrBlank()) {
            runCatching {
                val body = FormBody.Builder().add("token", token).build()
                val req = Request.Builder().url(GoogleDriveOAuthSpec.REVOKE_ENDPOINT).post(body).build()
                client.newCall(req).execute().close()
            }
        }
        preferences.clearSession(clearOAuthClient = clearOAuthClient)
    }

    private fun extractOAuthError(rawJson: String): String? = runCatching {
        val obj = JsonParser.parseString(rawJson).asJsonObject
        val desc = obj.get("error_description")?.asString?.takeIf { it.isNotBlank() }
        val err = obj.get("error")?.asString?.takeIf { it.isNotBlank() }
        desc ?: err
    }.getOrNull()

    private companion object {
        const val AUTH_TIMEOUT_MS = 180_000
        const val TOKEN_EXPIRY_MARGIN_MS = 60_000L
    }
}
