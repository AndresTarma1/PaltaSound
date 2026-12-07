package example.nucleus.ui.screens.settings

import example.nucleus.data.AppDirs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Uso de disco por área, estilo StorageUsage de Metrolist. */
data class StorageUsage(
    val imageCacheBytes: Long = 0L,
    val songsBytes: Long = 0L,
    val songCount: Int = 0,
    val databaseBytes: Long = 0L,
    val apiCacheBytes: Long = 0L,
    val logsBytes: Long = 0L,
) {
    val totalBytes: Long
        get() = imageCacheBytes + songsBytes + databaseBytes + apiCacheBytes + logsBytes
}

fun formatBytes(bytes: Long): String = when {
    bytes < 0L -> "\u2014"
    bytes < 1024L -> "$bytes B"
    bytes < 1024L * 1024L -> "${bytes / 1024L} KB"
    bytes < 1024L * 1024L * 1024L -> String.format("%.1f MB", bytes / (1024.0 * 1024.0))
    else -> String.format("%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
}

private fun dirSize(dir: File): Long {
    if (!dir.exists()) return 0L
    return runCatching {
        dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }.getOrDefault(0L)
}

/** Calcula el uso de disco en IO: caché de imágenes, descargas, BD, caché API y logs. */
suspend fun computeStorageUsage(): StorageUsage = withContext(Dispatchers.IO) {
    val songsDir = AppDirs.songsDir
    val songFiles = runCatching {
        if (songsDir.exists()) songsDir.walkTopDown().filter { it.isFile }.toList() else emptyList()
    }.getOrDefault(emptyList())
    StorageUsage(
        imageCacheBytes = dirSize(AppDirs.imageCacheDir),
        songsBytes = songFiles.sumOf { runCatching { it.length() }.getOrDefault(0L) },
        songCount = songFiles.size,
        databaseBytes = dirSize(AppDirs.databaseDir),
        apiCacheBytes = dirSize(File(System.getProperty("java.io.tmpdir"), "http_cache")),
        logsBytes = dirSize(AppDirs.logsDir),
    )
}
