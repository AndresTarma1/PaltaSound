package example.nucleus.data.theme

/**
 * Hex de color para temas: `RRGGBB` o `RRGGBBAA` (con o sin `#`). Devuelve
 * ARGB empaquetado en Long, o null si no parsea (o la entrada es nula).
 */
fun parseThemeColorHex(raw: String?): Long? {
    val clean = raw?.trim()?.removePrefix("#")?.removePrefix("0x") ?: return null
    return when (clean.length) {
        6 -> clean.toLongOrNull(16)?.let { 0xFF000000L or it }
        8 -> clean.toLongOrNull(16)?.let { it and 0xFFFFFFFFL }
        else -> null
    }
}

/** Formatea un ARGB: `#RRGGBB` si es opaco, `#AARRGGBB` si tiene transparencia. */
fun formatThemeColorHex(argb: Long): String =
    if ((argb ushr 24) == 0xFFL) {
        "#%06X".format(0xFFFFFFL and argb)
    } else {
        "#%08X".format(argb and 0xFFFFFFFFL)
    }
