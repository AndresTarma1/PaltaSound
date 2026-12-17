package example.nucleus.utils

import io.github.aakira.napier.Napier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Graphics
import java.lang.foreign.Arena
import java.lang.foreign.FunctionDescriptor
import java.lang.foreign.Linker
import java.lang.foreign.MemorySegment
import java.lang.foreign.SymbolLookup
import java.lang.foreign.ValueLayout
import java.lang.invoke.MethodHandle

/**
 * Recorte periódico de memoria nativa + cachés de Skia, al estilo del
 * `NativeMemoryTrimmer`/`SkiaCacheCleaner` de Metrolist.
 *
 * - Skia: purga de cachés de fuentes/recursos cada N canciones.
 * - Heap nativo: `malloc_trim` (Linux), `_heapmin` (Windows),
 *   `malloc_zone_pressure_relief` (macOS) para devolver páginas al SO.
 *
 * Binding FFM (java.lang.foreign) como [WorkingSetTrimmer], para que siga
 * funcionando en el binario GraalVM nativo. Todo es best-effort con
 * `runCatching`: si la plataforma no lo soporta, no hace nada.
 */
object NativeMemoryTrimmer {

    /** Purga de Skia cada este número de cambios de canción. */
    private const val SONGS_BETWEEN_PURGES = 5

    /** Tope defensivo de la caché de recursos de Skia (el flag de arranque ya fija 16M). */
    private const val SKIA_RESOURCE_CACHE_BYTES = 16 * 1024 * 1024

    private val linker: Linker = Linker.nativeLinker()
    private val arena: Arena = Arena.ofShared()
    private val osName: String = System.getProperty("os.name", "").lowercase()

    private val heapMin: MethodHandle? by lazy {
        if (!osName.contains("win")) return@lazy null
        runCatching {
            val lookup = SymbolLookup.libraryLookup("msvcrt", arena)
            linker.downcallHandle(
                lookup.find("_heapmin").orElseThrow(),
                FunctionDescriptor.of(ValueLayout.JAVA_INT),
            )
        }.onFailure { Napier.w("[mem] _heapmin unavailable: ${it.message}") }.getOrNull()
    }

    private val mallocTrim: MethodHandle? by lazy {
        if (!osName.contains("linux")) return@lazy null
        runCatching {
            // defaultLookup(): en Linux libc vive en el proceso; libraryLookup("c") falla
            // porque libc.so es un linker script y no una biblioteca ELF cargable.
            linker.downcallHandle(
                linker.defaultLookup().find("malloc_trim").orElseThrow(),
                FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.JAVA_LONG),
            )
        }.onFailure { Napier.w("[mem] malloc_trim unavailable: ${it.message}") }.getOrNull()
    }

    private val zonePressureRelief: Pair<MemorySegment, MethodHandle>? by lazy {
        if (!osName.contains("mac")) return@lazy null
        runCatching {
            val lookup = SymbolLookup.libraryLookup("c", arena)
            val defaultZone = linker.downcallHandle(
                lookup.find("malloc_default_zone").orElseThrow(),
                FunctionDescriptor.of(ValueLayout.ADDRESS),
            )
            val relief = linker.downcallHandle(
                lookup.find("malloc_zone_pressure_relief").orElseThrow(),
                FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.JAVA_LONG),
            )
            val zone = defaultZone.invokeWithArguments() as MemorySegment
            zone to relief
        }.onFailure { Napier.w("[mem] malloc_zone_pressure_relief unavailable: ${it.message}") }.getOrNull()
    }

    /** Purga las cachés de Skia (fuentes + recursos GPU). Seguro en cualquier hilo. */
    fun purgeSkiaCaches() {
        runCatching {
            if (Graphics.resourceCacheTotalLimit > SKIA_RESOURCE_CACHE_BYTES) {
                Graphics.resourceCacheTotalLimit = SKIA_RESOURCE_CACHE_BYTES
            }
            val beforeFonts = Graphics.fontCacheUsed
            val beforeResources = Graphics.resourceCacheTotalUsed
            Graphics.purgeAllCaches()
            Napier.d("[mem] skia purged (font ${beforeFonts / 1024}K->${Graphics.fontCacheUsed / 1024}K, resource ${beforeResources / 1024}K->${Graphics.resourceCacheTotalUsed / 1024}K)")
        }.onFailure { Napier.w("[mem] skia purge failed: ${it.message}") }
    }

    /**
     * Pide al asignador nativo que devuelva memoria libre al SO.
     * @return true si la plataforma lo soporta y la llamada no falló.
     */
    fun trimNativeHeap(): Boolean {
        val heapMinHandle = heapMin
        if (heapMinHandle != null) {
            return runCatching {
                heapMinHandle.invokeWithArguments()
                Napier.d("[mem] native heap trimmed (_heapmin)")
                true
            }.onFailure { Napier.w("[mem] _heapmin failed: ${it.message}") }.getOrDefault(false)
        }
        val trimHandle = mallocTrim
        if (trimHandle != null) {
            return runCatching {
                trimHandle.invokeWithArguments(0L)
                Napier.d("[mem] native heap trimmed (malloc_trim)")
                true
            }.onFailure { Napier.w("[mem] malloc_trim failed: ${it.message}") }.getOrDefault(false)
        }
        val mac = zonePressureRelief
        if (mac != null) {
            return runCatching {
                mac.second.invokeWithArguments(mac.first, 0L)
                Napier.d("[mem] native heap trimmed (zone_pressure_relief)")
                true
            }.onFailure { Napier.w("[mem] zone_pressure_relief failed: ${it.message}") }.getOrDefault(false)
        }
        return false
    }

    /** Purga Skia + recorta el heap nativo fuera del hilo de UI. */
    suspend fun trimNow() {
        withContext(Dispatchers.IO) {
            purgeSkiaCaches()
            trimNativeHeap()
        }
    }

    /**
     * Observa los cambios de canción y recorta cada [SONGS_BETWEEN_PURGES].
     * Pensado para llamarse una vez al arrancar la app.
     */
    fun startForSongs(scope: CoroutineScope, songs: Flow<String?>): Job =
        scope.launch(Dispatchers.Default) {
            var changes = 0
            songs
                .filterNotNull()
                .distinctUntilChanged()
                .drop(1)
                .collect {
                    if (++changes % SONGS_BETWEEN_PURGES == 0) {
                        trimNow()
                    }
                }
        }
}
