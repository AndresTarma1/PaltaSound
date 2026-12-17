package example.nucleus.canvas

import example.nucleus.network.AppHttpClient
import io.ktor.client.plugins.timeout
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

internal data class CanvasHttpResponse(
    val status: Int,
    val body: String,
) {
    val isSuccessful: Boolean get() = status in 200..299
}

internal class CanvasHttp {
    private val client get() = AppHttpClient.client

    val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        explicitNulls = false
    }

    suspend fun get(
        url: String,
        headers: Map<String, String> = emptyMap(),
        parameters: Map<String, String> = emptyMap(),
        timeoutMs: Long = DEFAULT_TIMEOUT_MS,
    ): CanvasHttpResponse {
        val response = client.get(url) {
            headers.forEach { (name, value) -> header(name, value) }
            parameters.forEach { (name, value) -> parameter(name, value) }
            timeout {
                requestTimeoutMillis = timeoutMs
                connectTimeoutMillis = timeoutMs.coerceAtMost(8_000L)
                socketTimeoutMillis = timeoutMs
            }
        }
        return CanvasHttpResponse(response.status.value, response.bodyAsText())
    }

    suspend fun postJson(
        url: String,
        body: String,
        headers: Map<String, String> = emptyMap(),
        timeoutMs: Long = DEFAULT_TIMEOUT_MS,
    ): CanvasHttpResponse {
        val response = client.post(url) {
            headers.forEach { (name, value) -> header(name, value) }
            contentType(ContentType.Application.Json)
            setBody(body)
            timeout {
                requestTimeoutMillis = timeoutMs
                connectTimeoutMillis = timeoutMs.coerceAtMost(8_000L)
                socketTimeoutMillis = timeoutMs
            }
        }
        return CanvasHttpResponse(response.status.value, response.bodyAsText())
    }

    companion object {
        const val DEFAULT_TIMEOUT_MS = 8_000L
    }
}

internal fun JsonObject?.canvasObj(key: String): JsonObject? = this?.get(key) as? JsonObject

internal fun JsonObject?.canvasArr(key: String): JsonArray? = this?.get(key) as? JsonArray

internal fun JsonObject?.canvasStr(key: String): String? =
    (this?.get(key) as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content
