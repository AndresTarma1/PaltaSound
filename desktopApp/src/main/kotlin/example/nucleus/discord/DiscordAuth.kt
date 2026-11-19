package example.nucleus.discord

import io.github.aakira.napier.Napier
import io.ktor.client.HttpClient
import io.ktor.client.request.forms.submitForm
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.http.URLBuilder
import io.ktor.http.parameters
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import java.security.MessageDigest
import java.security.SecureRandom

private const val TAG = "DiscordSvc"

@Serializable
data class DiscordAuthResult(
    val accessToken: String,
    val refreshToken: String,
    val expiresInSec: Long,
    val scope: String,
)

data class PkcePair(
    val verifier: String,
    val challenge: String,
)

@Serializable
data class DiscordAuthSession(
    val authorizeUrl: String,
    val redirectUri: String,
    val pkceVerifier: String,
    val state: String,
)

sealed class DiscordAuthException(
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause) {
    class NetworkFailure(cause: Throwable) : DiscordAuthException("Network failure: ${cause.message}", cause)
    class InvalidGrant(message: String = "Invalid or expired grant") : DiscordAuthException(message)
    class StateMismatch : DiscordAuthException("OAuth state mismatch")
}

/** Intercambio PKCE contra el token endpoint de Discord (API v10). */
class DiscordAuth(private val httpClient: HttpClient) {
    fun createSession(): DiscordAuthSession {
        val pkce = generatePkcePair()
        val state = generateState()

        val authorizeUrl = URLBuilder(DiscordDefaults.DISCORD_OAUTH_AUTHORIZE).apply {
            parameters.append("client_id", DiscordDefaults.DISCORD_APP_ID)
            parameters.append("response_type", "code")
            parameters.append("redirect_uri", DiscordDefaults.DISCORD_REDIRECT_URI)
            parameters.append("scope", DiscordDefaults.DISCORD_SCOPES)
            parameters.append("state", state)
            parameters.append("code_challenge_method", "S256")
            parameters.append("code_challenge", pkce.challenge)
        }.buildString()

        Napier.i("createSession: redirectUri=${DiscordDefaults.DISCORD_REDIRECT_URI}", tag = TAG)

        return DiscordAuthSession(
            authorizeUrl = authorizeUrl,
            redirectUri = DiscordDefaults.DISCORD_REDIRECT_URI,
            pkceVerifier = pkce.verifier,
            state = state,
        )
    }

    suspend fun exchangeCode(code: String, verifier: String, state: String, expectedState: String): DiscordAuthResult {
        if (state != expectedState) {
            Napier.w("exchangeCode: state mismatch", tag = TAG)
            throw DiscordAuthException.StateMismatch()
        }
        return performTokenExchange(
            grantType = "authorization_code",
            extraParams = mapOf(
                "code" to code,
                "redirect_uri" to DiscordDefaults.DISCORD_REDIRECT_URI,
                "code_verifier" to verifier,
            ),
        )
    }

    suspend fun refresh(refreshToken: String): DiscordAuthResult = performTokenExchange(
        grantType = "refresh_token",
        extraParams = mapOf("refresh_token" to refreshToken),
    )

    private suspend fun performTokenExchange(grantType: String, extraParams: Map<String, String>): DiscordAuthResult {
        try {
            val response: HttpResponse = httpClient.submitForm(
                url = DiscordDefaults.DISCORD_OAUTH_TOKEN,
                formParameters = parameters {
                    append("client_id", DiscordDefaults.DISCORD_APP_ID)
                    append("grant_type", grantType)
                    extraParams.forEach { (name, value) -> append(name, value) }
                },
            )
            val body = response.bodyAsText()
            if (response.status.value in 200..299) {
                val json = Json.parseToJsonElement(body).jsonObject
                return DiscordAuthResult(
                    accessToken = json["access_token"]?.jsonPrimitive?.content ?: "",
                    refreshToken = json["refresh_token"]?.jsonPrimitive?.content ?: "",
                    expiresInSec = json["expires_in"]?.jsonPrimitive?.long ?: 0L,
                    scope = json["scope"]?.jsonPrimitive?.content ?: DiscordDefaults.DISCORD_SCOPES,
                )
            }
            val errorCode = runCatching {
                Json.parseToJsonElement(body).jsonObject["error"]?.jsonPrimitive?.content
            }.getOrNull()
            if (response.status == HttpStatusCode.BadRequest && errorCode == "invalid_grant") {
                Napier.w("token exchange: invalid_grant on $grantType", tag = TAG)
                throw DiscordAuthException.InvalidGrant()
            }
            throw DiscordAuthException.NetworkFailure(Exception("HTTP ${response.status.value}: $body"))
        } catch (e: DiscordAuthException) {
            throw e
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            throw DiscordAuthException.NetworkFailure(e)
        }
    }

    companion object {
        private val secureRandom = SecureRandom()

        fun generatePkcePair(): PkcePair {
            val verifierBytes = ByteArray(64).also { secureRandom.nextBytes(it) }
            val verifier = base64UrlEncode(verifierBytes)
            val challenge = base64UrlEncode(MessageDigest.getInstance("SHA-256").digest(verifier.encodeToByteArray()))
            return PkcePair(verifier, challenge)
        }

        fun generateState(): String = base64UrlEncode(ByteArray(16).also { secureRandom.nextBytes(it) })

        private fun base64UrlEncode(data: ByteArray): String =
            java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(data)
    }
}
