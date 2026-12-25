package example.nucleus.ui.components.player

import kotlin.math.abs

/**
 * Reloj continuo para las letras, inspirado en el LiveClock de Sonora.
 *
 * El reproductor entrega la posición a saltos (cada ~400 ms). Entre muestra y
 * muestra este reloj avanza con el reloj monótono real, a la velocidad de
 * reproducción, y cuando llega una muestra nueva reparte la diferencia en vez
 * de reiniciar una animación de duración fija. Así una muestra tardía no hace
 * que el barrido se acelere de golpe y una muestra adelantada no lo frena.
 */
internal class LyricsLiveClock(
    private val nanoTime: () -> Long = System::nanoTime,
) {
    private companion object {
        const val SETTLE_MS = 1_000.0
        const val JUMP_MS = 2_000.0
    }

    private var baseMs: Double = 0.0
    private var sinceNanos: Long? = null
    private var correctionMs: Double = 0.0
    private var settleMs: Double = SETTLE_MS
    private var rate: Double = 1.0

    val isRunning: Boolean get() = sinceNanos != null

    /** Cambia la velocidad sin saltar: fija la posición actual como nueva base. */
    fun setRate(newRate: Double, nowNanos: Long = nanoTime()) {
        val clamped = newRate.takeIf { it.isFinite() && it > 0.0 }?.coerceIn(0.25, 3.0) ?: 1.0
        if (clamped == rate) return
        val shown = positionAt(nowNanos)
        baseMs = shown
        sinceNanos = if (isRunning) nowNanos else null
        correctionMs = 0.0
        settleMs = SETTLE_MS
        rate = clamped
    }

    /** Coloca el reloj en [positionMs], corriendo desde [nowNanos] o aparcado. */
    fun reset(positionMs: Long, running: Boolean, nowNanos: Long = nanoTime()) {
        baseMs = positionMs.coerceAtLeast(0L).toDouble()
        sinceNanos = if (running) nowNanos else null
        correctionMs = 0.0
        settleMs = SETTLE_MS
    }

    /**
     * Ajusta el reloj hacia una muestra del reproductor. Una diferencia pequeña
     * se reparte suavemente; un salto grande (seek/reinicio) se aplica de golpe.
     */
    fun correct(towardMs: Long, nowNanos: Long = nanoTime()) {
        if (!isRunning) {
            reset(towardMs, running = true, nowNanos = nowNanos)
            return
        }
        val toward = towardMs.coerceAtLeast(0L).toDouble()
        val shown = positionAt(nowNanos)
        val gap = toward - shown
        sinceNanos = nowNanos
        if (abs(gap) > JUMP_MS) {
            baseMs = toward
            correctionMs = 0.0
            settleMs = SETTLE_MS
            return
        }
        baseMs = shown
        correctionMs = gap
        // Una corrección negativa se reparte durante más tiempo que la propia
        // discrepancia para que el reloj siga avanzando sin retroceder de golpe.
        settleMs = SETTLE_MS + abs(gap)
    }

    fun positionAt(nowNanos: Long = nanoTime()): Double {
        val since = sinceNanos ?: return baseMs
        val elapsedMs = ((nowNanos - since).coerceAtLeast(0L)) / 1_000_000.0
        val blend = if (settleMs <= 0.0) 1.0 else (elapsedMs / settleMs).coerceIn(0.0, 1.0)
        return (baseMs + elapsedMs * rate + correctionMs * blend).coerceAtLeast(0.0)
    }
}
