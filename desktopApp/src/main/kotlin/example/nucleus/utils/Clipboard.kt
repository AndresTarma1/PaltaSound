package example.nucleus.utils

/** Copia texto al portapapeles del sistema (enlaces para compartir). Best-effort: en
 * Native Image sin AWT o sin sesión gráfica devuelve false en vez de romper.
 */
fun copyTextToClipboard(text: String): Boolean = runCatching {
    val clipboard = java.awt.Toolkit.getDefaultToolkit().systemClipboard
    clipboard.setContents(java.awt.datatransfer.StringSelection(text), null)
    true
}.getOrDefault(false)
