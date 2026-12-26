package example.nucleus.data.theme

import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

@Serializable
data class ThemeExportEnvelope(
    val format: String = "paltasound.theme",
    val schemaVersion: Int = 1,
    val id: String = "",
    val name: String = "",
    val author: String = "",
    val config: ThemeConfig = ThemeConfig.Defaults,
    /**
     * Variantes de color del mismo tema (p. ej. Claro/Oscuro/AMOLED), cada una
     * como sección de color completa. La config base es el fallback; la
     * variante activa se recuerda en `config.extensions`.
     */
    val variants: Map<String, ThemeColorConfig> = emptyMap(),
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

    /**
     * Tema como archivo (un .json en la carpeta de temas). Acepta el sobre
     * completo ([ThemeExportEnvelope], detectado por la clave `config`) y, como
     * tolerancia, un [ThemeConfig] pelado (el nombre lo aporta la UI con el
     * nombre del archivo). Un schema más nuevo se rechaza con el motivo en el
     * mensaje. Tolera BOM UTF-8 (los editores de Windows lo añaden a veces).
     */
    fun decodeThemeFile(raw: String): Result<ThemeExportEnvelope> = runCatching {
        val root = storage.parseToJsonElement(raw.trimStart('\uFEFF'))
        require(root is JsonObject) { "Theme file must be a JSON object" }
        if (root.containsKey("config")) {
            val envelope = storage.decodeFromJsonElement(ThemeExportEnvelope.serializer(), root)
            require(envelope.format == ThemeExportEnvelope.FORMAT) {
                "Unsupported theme file format: ${envelope.format}"
            }
            require(envelope.schemaVersion <= ThemeConfig.CURRENT_SCHEMA_VERSION) {
                "Unsupported theme file schemaVersion ${envelope.schemaVersion} " +
                    "(current ${ThemeConfig.CURRENT_SCHEMA_VERSION})"
            }
            require(envelope.config.schemaVersion <= ThemeConfig.CURRENT_SCHEMA_VERSION) {
                "Unsupported theme schemaVersion ${envelope.config.schemaVersion} " +
                    "(current ${ThemeConfig.CURRENT_SCHEMA_VERSION})"
            }
            envelope.copy(config = envelope.config.sanitized())
        } else {
            val bare = storage.decodeFromJsonElement(ThemeConfig.serializer(), root)
            require(bare.schemaVersion <= ThemeConfig.CURRENT_SCHEMA_VERSION) {
                "Unsupported theme schemaVersion ${bare.schemaVersion} " +
                    "(current ${ThemeConfig.CURRENT_SCHEMA_VERSION})"
            }
            ThemeExportEnvelope(schemaVersion = ThemeConfig.CURRENT_SCHEMA_VERSION, config = bare.sanitized())
        }
    }

    fun encodeProfiles(profiles: List<ThemeProfile>): String =
        storage.encodeToString(profiles)

    fun decodeProfiles(raw: String): Result<List<ThemeProfile>> = runCatching {
        storage.decodeFromString<List<ThemeProfile>>(raw)
    }
}