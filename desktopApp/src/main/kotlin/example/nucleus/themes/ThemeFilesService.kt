package example.nucleus.themes

import example.nucleus.data.repository.ThemeConfigRepository
import example.nucleus.data.theme.ThemeColorConfig
import example.nucleus.data.theme.ThemeConfig
import example.nucleus.data.theme.ThemeConfigJson
import example.nucleus.data.theme.ThemeExportEnvelope
import example.nucleus.platform.AppPaths
import example.nucleus.platform.NativeDesktop
import java.io.File
import java.nio.file.FileSystems
import java.nio.file.Path
import java.nio.file.StandardWatchEventKinds.ENTRY_CREATE
import java.nio.file.StandardWatchEventKinds.ENTRY_DELETE
import java.nio.file.StandardWatchEventKinds.ENTRY_MODIFY
import java.nio.file.StandardWatchEventKinds.OVERFLOW
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext

/** Un archivo de tema concreto: sobre con su config completa ya saneada. */
data class ThemeVariant(
    /** Ruta relativa a la carpeta de temas (incluye subcarpeta si la hay). */
    val relativePath: String,
    val fileName: String,
    val name: String,
    val author: String,
    val config: ThemeConfig,
    /** Variantes de color del mismo tema (Claro/Oscuro/AMOLED…), si las trae. */
    val variants: Map<String, ThemeColorConfig> = emptyMap(),
)

/**
 * Grupo de variantes. Un JSON suelto en la raíz es un tema de una variante;
 * una subcarpeta agrupa variantes de un mismo tema (p. ej. día/noche), como
 * en Sonora.
 */
data class ThemeFileGroup(
    /** Nombre de subcarpeta, o la ruta relativa cuando es un archivo suelto. */
    val id: String,
    val displayName: String,
    val variants: List<ThemeVariant>,
)

/**
 * Temas como archivos JSON en `<roaming>/themes/`, al estilo Sonora:
 *  - Escaneo + watcher (`WatchService`) que publica la galería y **reaplica el
 *    tema activo al editar su archivo** (hot-reload, sin reiniciar).
 *  - Aplicar = escribir la sección de COLOR del sobre en
 *    [ThemeConfigRepository] (que ya puentea a preferencias legacy y a
 *    `LocalThemeConfig`). El resto (rail, mini player, barra, cristal,
 *    tipografía, motion) queda como lo tenga el usuario: un tema es color.
 *  - Guardar/eliminar/importar operan solo dentro de esa carpeta.
 *
 * El archivo activo se recuerda en `ThemeConfig.extensions` para que sobreviva
 * a reinicios; al arrancar solo se sincroniza el hash del contenido, nunca se
 * reescribe la config (evitaría pisar cambios hechos a mano con el archivo
 * inactivo).
 */
class ThemeFilesService(
    private val themeConfigRepository: ThemeConfigRepository,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) {

    private val _groups = MutableStateFlow<List<ThemeFileGroup>>(emptyList())
    val groups: StateFlow<List<ThemeFileGroup>> = _groups.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    /** Último fallo de hot-reload para mostrarlo en la galería; null = sin error. */
    val error: StateFlow<String?> = _error.asStateFlow()

    val activeThemeFile: Flow<String?> = themeConfigRepository.config
        .map { it.extensions[ThemeConfig.EXT_ACTIVE_THEME_FILE] }
        .distinctUntilChanged()

    /** Variante activa del tema archivo (null = la config base del archivo). */
    val activeThemeVariant: Flow<String?> = themeConfigRepository.config
        .map { it.extensions[ThemeConfig.EXT_ACTIVE_THEME_VARIANT] }
        .distinctUntilChanged()

    private var watchJob: Job? = null
    private var watcher: java.nio.file.WatchService? = null

    /** Firma del contenido del archivo activo (mtime:length) en el último apply. */
    @Volatile
    private var lastAppliedSignature: String? = null

    init {
        start()
    }

    fun themesDir(): Path = File(AppPaths.themesDir).toPath()

    fun start() {
        if (watchJob != null) return
        watchJob = scope.launch { watchLoop() }
    }

    suspend fun refresh() {
        _groups.value = scan()
        maybeReapplyActive()
    }

    /** Aplica el archivo (o una de sus variantes): solo la sección de COLOR
     *  pasa a ser tema vigente. Rail, mini player, barra de progreso,
     *  tipografía, motion y cristal se quedan como los tenga el usuario. */
    suspend fun applyVariant(relativePath: String, variantName: String? = null): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val file = resolveFile(relativePath).getOrThrow()
                val envelope = ThemeConfigJson.decodeThemeFile(file.readText())
                    .getOrElse { error -> error("Archivo de tema inválido: ${error.message}") }
                val themeName = envelope.name.ifBlank { file.nameWithoutExtension }
                val variantColor = variantName?.let { envelope.variants[it] }
                themeConfigRepository.update { current ->
                    val extensions = current.extensions.toMutableMap()
                    extensions[ThemeConfig.EXT_ACTIVE_THEME_FILE] = relativePath
                    extensions[ThemeConfig.EXT_ACTIVE_THEME_NAME] = themeName
                    if (variantColor != null) {
                        extensions[ThemeConfig.EXT_ACTIVE_THEME_VARIANT] = variantName!!
                    } else {
                        extensions.remove(ThemeConfig.EXT_ACTIVE_THEME_VARIANT)
                    }
                    current.copy(
                        color = variantColor ?: envelope.config.color,
                        updatedAtEpochMs = System.currentTimeMillis(),
                        extensions = extensions,
                    )
                }
                lastAppliedSignature = signatureOf(file)
            }
        }

    /** Deja de considerar activo el archivo (la config vigente se conserva). */
    suspend fun clearActive(): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            themeConfigRepository.update { current ->
                current.copy(
                    extensions = current.extensions -
                        ThemeConfig.EXT_ACTIVE_THEME_FILE -
                        ThemeConfig.EXT_ACTIVE_THEME_NAME -
                        ThemeConfig.EXT_ACTIVE_THEME_VARIANT,
                )
            }
            lastAppliedSignature = null
        }
    }

    /** Guarda la config vigente como nuevo archivo JSON en la carpeta de temas. */
    suspend fun saveCurrentTheme(name: String, author: String): Result<Path> =
        saveThemeFile(name, author, themeConfigRepository.config.value.sanitized())

    /** Guarda una config arbitraria (p. ej. el borrador del creador) como archivo. */
    suspend fun saveThemeFile(name: String, author: String, config: ThemeConfig): Result<Path> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(name.isNotBlank()) { "Theme name is required" }
                val root = themesDir().toFile().apply { if (!exists()) mkdirs() }
                val base = sanitizeFileName(name)
                var file = File(root, "$base.json")
                var index = 2
                while (file.exists()) {
                    file = File(root, "$base-$index.json")
                    index++
                }
                val envelope = ThemeExportEnvelope(
                    schemaVersion = ThemeConfig.CURRENT_SCHEMA_VERSION,
                    id = "",
                    name = name.trim(),
                    author = author.trim(),
                    config = config.sanitized().copy(updatedAtEpochMs = System.currentTimeMillis()),
                )
                file.writeText(ThemeConfigJson.prettyJson.encodeToString(envelope))
                refresh()
                file.toPath()
            }
        }

    /**
     * Aplica una config arbitraria (borrador del creador) como tema vigente.
     * Solo pasa la sección de color: el chrome del usuario no se toca. Quitar
     * el archivo activo es intencional: un borrador manual deja de seguir a
     * ningún archivo hasta que se vuelva a aplicar uno.
     */
    suspend fun applyDraft(config: ThemeConfig): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            themeConfigRepository.update { current ->
                current.copy(
                    color = config.sanitized().color,
                    updatedAtEpochMs = System.currentTimeMillis(),
                    extensions = current.extensions
                        - ThemeConfig.EXT_ACTIVE_THEME_FILE
                        - ThemeConfig.EXT_ACTIVE_THEME_NAME,
                )
            }
            lastAppliedSignature = null
        }
    }

    /** Importa un JSON elegido con el picker y lo copia a la carpeta de temas. */
    suspend fun importThemeFile(dialogTitle: String): Result<ThemeVariant?> = withContext(Dispatchers.IO) {
        runCatching {
            val picked = NativeDesktop.pickOpenFile(
                title = dialogTitle,
                filterDescription = "JSON",
                extensions = listOf("json"),
            ) ?: return@runCatching null
            val source = File(picked)
            require(source.isFile) { "Not a file: $picked" }
            val raw = source.readText()
            // Validar antes de copiar: un JSON inválido no entra a la carpeta.
            ThemeConfigJson.decodeThemeFile(raw).getOrThrow()
            val root = themesDir().toFile().apply { if (!exists()) mkdirs() }
            val base = sanitizeFileName(source.nameWithoutExtension)
            var target = File(root, "${base}.json")
            var index = 2
            while (target.exists()) {
                target = File(root, "$base-$index.json")
                index++
            }
            source.copyTo(target, overwrite = false)
            refresh()
            val relative = relativePathOf(target)
            parseVariant(target)?.copy(relativePath = relative)
        }
    }

    /** Borra el archivo (y desactiva antes si era el activo). */
    suspend fun deleteVariant(relativePath: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val file = resolveFile(relativePath).getOrThrow()
            if (activeThemeFile.first() == relativePath) clearActive()
            if (!file.delete()) error("Could not delete ${file.name}")
            refresh()
        }
    }

    fun openThemesFolder() {
        val root = themesDir().toFile()
        if (!root.exists()) root.mkdirs()
        NativeDesktop.openFolder(root)
    }

    // --- internals ---

    private fun resolveFile(relativePath: String): Result<File> = runCatching {
        val root = themesDir().toFile()
        val file = File(root, relativePath).canonicalFile
        check(file.path.startsWith(root.canonicalFile.path)) {
            "Theme path escapes the themes folder: $relativePath"
        }
        check(file.isFile) { "Theme file not found: $relativePath" }
        file
    }

    private fun relativePathOf(file: File): String {
        val root = themesDir().toFile().canonicalFile
        val relative = file.canonicalFile.relativeTo(root)
        return relative.invariantSeparatorsPath
    }

    private fun parseVariant(file: File): ThemeVariant? {
        val envelope = ThemeConfigJson.decodeThemeFile(runCatching { file.readText() }.getOrDefault(""))
            .getOrElse { return null }
        return ThemeVariant(
            relativePath = relativePathOf(file),
            fileName = file.name,
            name = envelope.name.ifBlank { file.nameWithoutExtension },
            author = envelope.author,
            config = envelope.config,
            variants = envelope.variants,
        )
    }

    private suspend fun scan(): List<ThemeFileGroup> = withContext(Dispatchers.IO) {
        val root = themesDir().toFile()
        if (!root.exists()) return@withContext emptyList()
        val loose = mutableListOf<ThemeVariant>()
        val grouped = linkedMapOf<String, MutableList<ThemeVariant>>()

        root.listFiles()?.sortedBy { it.name.lowercase() }?.forEach { entry ->
            when {
                entry.isFile && entry.extension.equals("json", ignoreCase = true) -> {
                    parseVariant(entry)?.let { loose += it }
                }
                entry.isDirectory -> {
                    val variants = entry.listFiles()
                        ?.filter { it.isFile && it.extension.equals("json", ignoreCase = true) }
                        ?.sortedBy { it.name.lowercase() }
                        ?.mapNotNull(::parseVariant)
                        .orEmpty()
                    if (variants.isNotEmpty()) grouped[entry.name] = variants.toMutableList()
                }
            }
        }

        buildList {
            loose.forEach { variant ->
                add(ThemeFileGroup(id = variant.relativePath, displayName = variant.name, variants = listOf(variant)))
            }
            grouped.forEach { (dirName, variants) ->
                add(ThemeFileGroup(id = dirName, displayName = dirName, variants = variants))
            }
        }
    }

    private suspend fun watchLoop() {
        val root = themesDir().toFile()
        if (!root.exists()) root.mkdirs()
        val service = FileSystems.getDefault().newWatchService()
        watcher = service
        registerRecursively(service, root.toPath())
        _groups.value = scan()
        // Primer escaneo: solo fija la firma del activo; nunca reescribe la config
        // (podría pisar ajustes hechos a mano con el archivo desincronizado).
        activeThemeFile.first()?.let { active ->
            runCatching { resolveFile(active).getOrNull() }
                .getOrNull()
                ?.takeIf { it.isFile }
                ?.let { lastAppliedSignature = signatureOf(it) }
        }

        while (true) {
            val key = runInterruptible { service.take() }
            var dirty = false
            val newDirs = mutableListOf<Path>()
            for (event in key.pollEvents()) {
                when (event.kind()) {
                    OVERFLOW -> dirty = true
                    ENTRY_CREATE -> {
                        val child = (key.watchable() as Path).resolve(event.context() as Path)
                        if (child.toFile().isDirectory) newDirs.add(child)
                        dirty = true
                    }
                    ENTRY_DELETE, ENTRY_MODIFY -> dirty = true
                }
            }
            key.reset()
            newDirs.forEach { registerRecursively(service, it) }
            if (dirty) {
                // Debounce: los editores suelen escribir en ráfaga.
                delay(250)
                drainPending(service)
                try {
                    _groups.value = scan()
                    maybeReapplyActive()
                } catch (failure: Throwable) {
                    if (failure is kotlinx.coroutines.CancellationException) throw failure
                    _error.value = failure.message ?: "Theme reload failed"
                }
            }
        }
    }

    private fun drainPending(service: java.nio.file.WatchService) {
        while (true) {
            val key = service.poll() ?: break
            key.pollEvents()
            key.reset()
        }
    }

    private fun registerRecursively(service: java.nio.file.WatchService, dir: Path) {
        runCatching {
            dir.register(service, ENTRY_CREATE, ENTRY_DELETE, ENTRY_MODIFY)
            dir.toFile().listFiles { f -> f.isDirectory }
                ?.sortedBy { it.name }
                ?.forEach { registerRecursively(service, it.toPath()) }
        }
    }

    /** Hot-reload: si el contenido del archivo activo cambió, se reaplica. */
    private suspend fun maybeReapplyActive() {
        val active = activeThemeFile.first() ?: return
        val activeVariant = activeThemeVariant.first()
        val file = resolveFile(active).getOrNull() ?: return
        if (!file.isFile) return
        val signature = signatureOf(file)
        if (signature == lastAppliedSignature) return
        if (lastAppliedSignature == null) {
            // Sin apply previo en esta sesión: solo sincroniza, no pisa.
            lastAppliedSignature = signature
            return
        }
        applyVariant(active, activeVariant).onFailure { failure ->
            _error.value = failure.message ?: "Theme reload failed"
        }
    }

    private fun signatureOf(file: File): String = "${file.lastModified()}:${file.length()}"

    private fun sanitizeFileName(name: String): String {
        val cleaned = name.trim()
            .replace(Regex("""[\\/:*?"<>|]"""), "")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .take(64)
        return cleaned.ifBlank { "theme" }
    }
}
