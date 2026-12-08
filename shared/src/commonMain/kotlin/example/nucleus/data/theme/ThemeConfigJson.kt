package example.nucleus.data.theme

import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class ThemeExportEnvelope(
    val format: String = "paltasound.theme",
    val schemaVersion: Int = 1,
    val id: String = "",
    val name: String = "",
    val config: ThemeConfig = ThemeConfig.Defaults,
) {
    companion object {
        const val FORMAT = "paltasound.theme"
    }
}

object ThemeConfigJson {

    val storage: Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        coerceInputValues = true
    }

    val pretty: Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        coerceInputValues = true
        prettyPrint = true
    }

    val json: Json get() = storage

    val prettyJson: Json get() = pretty

    fun encode(config: ThemeConfig): String = storage.encodeToString(config)

    fun encodePretty(config: ThemeConfig): String = pretty.encodeToString(config)

    fun decode(raw: String): Result<ThemeConfig> = runCatching {
        val decoded = storage.decodeFromString<ThemeConfig>(raw)
        require(decoded.schemaVersion <= ThemeConfig.CURRENT_SCHEMA_VERSION) {
            "Unsupported theme schemaVersion ${decoded.schemaVersion} " +
                "(current ${ThemeConfig.CURRENT_SCHEMA_VERSION})"
        }
        decoded
    }

    fun encodeExport(envelope: ThemeExportEnvelope): String = pretty.encodeToString(envelope)

    fun encodeExport(config: ThemeConfig, id: String = "", name: String = ""): String =
        encodeExport(
            ThemeExportEnvelope(
                schemaVersion = ThemeConfig.CURRENT_SCHEMA_VERSION,
                id = id,
                name = name,
                config = config,
            ),
        )

    fun decodeExport(raw: String): Result<ThemeExportEnvelope> = runCatching {
        val decoded = storage.decodeFromString<ThemeExportEnvelope>(raw)
        require(decoded.format == ThemeExportEnvelope.FORMAT) {
            "Unsupported theme export format: ${decoded.format}"
        }
        require(decoded.schemaVersion <= ThemeConfig.CURRENT_SCHEMA_VERSION) {
            "Unsupported theme export schemaVersion ${decoded.schemaVersion} " +
                "(current ${ThemeConfig.CURRENT_SCHEMA_VERSION})"
        }
        require(decoded.config.schemaVersion <= ThemeConfig.CURRENT_SCHEMA_VERSION) {
            "Unsupported theme schemaVersion ${decoded.config.schemaVersion} " +
                "(current ${ThemeConfig.CURRENT_SCHEMA_VERSION})"
        }
        decoded
    }

    fun encodeProfiles(profiles: List<ThemeProfile>): String =
        storage.encodeToString(profiles)

    fun decodeProfiles(raw: String): Result<List<ThemeProfile>> = runCatching {
        storage.decodeFromString<List<ThemeProfile>>(raw)
    }
}