package example.nucleus.discord

import io.github.aakira.napier.Napier
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.util.Locale
import java.util.UUID

private const val TAG = "DiscordSvc"

/** Identidad de "navegador" que el gateway de Discord espera en identify/super-properties. */
object DiscordPlatform {
    val systemLocale: String get() = Locale.getDefault().toString()

    val os: String = run {
        val name = System.getProperty("os.name") ?: "Linux"
        when {
            name.contains("win", ignoreCase = true) -> "Windows"
            name.contains("mac", ignoreCase = true) -> "Mac OS X"
            else -> "Linux"
        }
    }

    val browser: String = when (os) {
        "Windows" -> "Discord Windows"
        "Mac OS X" -> "Discord Mac"
        else -> "Discord Linux"
    }

    const val device: String = "PaltaSound Desktop"

    val osVersion: String = System.getProperty("os.version") ?: ""

    val userAgent: String = when (os) {
        "Windows" -> "Discord-Windows/314013;RNA"
        "Mac OS X" -> "Discord-Mac/314013;RNA"
        else -> "Discord-Linux/314013;RNA"
    }
}

object DiscordSuperProperties {
    private const val CLIENT_VERSION = "314.13 - Stable"
    private const val CLIENT_BUILD_NUMBER = 314013
    private const val RELEASE_CHANNEL = "googleRelease"

    @Volatile private var vendorId: String? = null
    @Volatile private var clientUuid: String? = null
    @Volatile private var cachedSuperProperties: JsonObject? = null
    @Volatile private var cachedBase64: String? = null

    /** Se llama una vez al iniciar, con los IDs persistidos en preferencias. */
    fun configure(vendorId: String, clientUuid: String) {
        val changed = this.vendorId != vendorId || this.clientUuid != clientUuid
        this.vendorId = vendorId
        this.clientUuid = clientUuid
        if (changed) reset()
    }

    fun reset() {
        cachedSuperProperties = null
        cachedBase64 = null
    }

    val superPropertiesJson: JsonObject
        get() {
            cachedSuperProperties?.let { return it }
            val vendor = vendorId ?: UUID.randomUUID().toString()
            val client = clientUuid ?: UUID.randomUUID().toString()
            Napier.d("superProperties: building (vendorId=${vendor.take(8)})", tag = TAG)
            return buildJsonObject {
                put("os", DiscordPlatform.os)
                put("browser", DiscordPlatform.browser)
                put("device", DiscordPlatform.device)
                put("system_locale", DiscordPlatform.systemLocale)
                put("client_version", CLIENT_VERSION)
                put("release_channel", RELEASE_CHANNEL)
                put("device_vendor_id", vendor)
                put("client_uuid", client)
                put("client_launch_id", UUID.randomUUID().toString())
                put("os_version", DiscordPlatform.osVersion)
                put("os_sdk_version", DiscordPlatform.osVersion)
                put("client_build_number", CLIENT_BUILD_NUMBER)
                put("client_event_source", JsonNull)
                put("design_id", 0)
            }.also { cachedSuperProperties = it }
        }

    val base64: String
        get() {
            cachedBase64?.let { return it }
            return java.util.Base64.getEncoder()
                .encodeToString(superPropertiesJson.toString().encodeToByteArray())
                .also {
                    Napier.d("superProperties: base64 encoded (length=${it.length})", tag = TAG)
                    cachedBase64 = it
                }
        }
}
