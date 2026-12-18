package example.nucleus.player

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Curva de ganancia equal-power para el crossfade entre dos pistas. */
object CrossfadeEnvelope {
    /** Devuelve (gainIncoming, gainOutgoing) para un progreso normalizado 0..1. */
    fun gains(progress: Float): Pair<Float, Float> {
        val t = progress.coerceIn(0f, 1f)
        val angle = t * (PI.toFloat() / 2f)
        return sin(angle) to cos(angle)
    }
}
