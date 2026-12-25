package example.nucleus.lyrics

import io.github.aakira.napier.Napier
import kotlinx.coroutines.CancellationException

/**
 * Los proveedores de letras se consultan según el orden y las fuentes activas
 * que elija el usuario (BetterLyrics, Portato, lrc.red, Unison, YouTube Music,
 * LRCLIB, Kugou, NetEase, Genius). Un fallo
 * de red/DNS en uno de ellos NO es un error de la app: simplemente toca
 * probar con el siguiente. Este helper lo registra como aviso (no SEVERE)
 * para no alarmar en el log; los fallos de verdad (parseo, bugs) siguen
 * siendo Napier.e con stack trace.
 */
internal fun logLyricsFetchFailure(tag: String, e: Throwable): Nothing? {
    if (e is CancellationException) throw e
    if (isNetworkUnreachable(e)) {
        Napier.w("[$tag] sin red/DNS (${e::class.simpleName}): se prueba el siguiente proveedor")
    } else {
        Napier.e("[$tag] fetch failed", e)
    }
    return null
}

/** DNS sin respuesta, host desconocido, conexión rechazada, timeout… */
internal fun isNetworkUnreachable(e: Throwable): Boolean {
    var cause: Throwable? = e
    while (cause != null) {
        if (cause is java.nio.channels.UnresolvedAddressException ||
            cause is java.net.UnknownHostException ||
            cause is java.net.ConnectException ||
            cause is java.net.NoRouteToHostException ||
            cause is java.net.SocketTimeoutException
        ) {
            return true
        }
        cause = cause.cause
    }
    return false
}
