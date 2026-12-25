package example.nucleus.lyrics

/**
 * Fuentes de letras configurables. El id se persiste en preferencias; no cambiarlo
 * sin migrar los ajustes guardados.
 */
enum class LyricsSource(val id: String) {
    BETTER_LYRICS("betterlyrics"),
    PORTATO("portato"),
    LRC_RED("lrcred"),
    UNISON("unison"),
    LRCLIB("lrclib"),
    KUGOU("kugou"),
    YOUTUBE("youtube"),
    NETEASE("netease"),
    GENIUS("genius");

    companion object {
        fun fromId(id: String): LyricsSource? = entries.firstOrNull { it.id == id }
    }
}

/** Orden por defecto de todas las fuentes conocidas. */
val DefaultLyricsSourceOrder: List<LyricsSource> = LyricsSource.entries.toList()

/** Fuentes activas de fábrica; NetEase y Genius empiezan desactivadas como en Sonora. */
val DefaultEnabledLyricsSources: Set<LyricsSource> = setOf(
    LyricsSource.BETTER_LYRICS,
    LyricsSource.PORTATO,
    LyricsSource.LRC_RED,
    LyricsSource.UNISON,
    LyricsSource.LRCLIB,
    LyricsSource.KUGOU,
    LyricsSource.YOUTUBE,
)

data class LyricsProviderSettings(
    val order: List<LyricsSource> = DefaultLyricsSourceOrder,
    val enabled: Set<LyricsSource> = DefaultEnabledLyricsSources,
    val wordSyncedFirst: Boolean = true,
)

/**
 * Mantiene el orden guardado y coloca las fuentes nuevas en el hueco que les
 * corresponde según el orden por defecto, sin perder las que ya hubiera.
 */
fun normalizeLyricsSourceOrder(saved: List<LyricsSource>): List<LyricsSource> {
    val order = saved.distinct().toMutableList()
    for ((index, source) in DefaultLyricsSourceOrder.withIndex()) {
        if (source in order) continue
        val next = DefaultLyricsSourceOrder
            .subList(index + 1, DefaultLyricsSourceOrder.size)
            .firstOrNull { it in order }
        val insertAt = if (next != null) order.indexOf(next) else order.size
        order.add(insertAt, source)
    }
    return order
}
