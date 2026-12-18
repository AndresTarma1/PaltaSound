package example.nucleus.utils

/**
 * Pide una pasada de GC tras liberar recursos nativos pesados (libmpv, texturas
 * D3D11, buffers de vídeo) o al salir de una pantalla que mantenía muchos
 * bitmaps/Composables vivos (Now Playing).
 *
 * Se hace en un hilo daemon fuera del hilo de UI y con un pequeño retardo para
 * que los cierres nativos y los finalizers terminen antes de recolectar. Las
 * peticiones cercanas se agrupan para no lanzar varios GC seguidos.
 */
fun requestGcAfterRelease(delayMs: Long = 350L) {
    synchronized(gcLock) {
        if (gcPending) return
        gcPending = true
    }
    Thread({
        try {
            if (delayMs > 0L) Thread.sleep(delayMs)
            System.gc()
        } catch (_: InterruptedException) {
            // Si la app se está cerrando no hace falta recolectar.
        } finally {
            synchronized(gcLock) { gcPending = false }
        }
    }, "paltasound-gc").apply {
        isDaemon = true
        start()
    }
}

private val gcLock = Any()
private var gcPending = false
