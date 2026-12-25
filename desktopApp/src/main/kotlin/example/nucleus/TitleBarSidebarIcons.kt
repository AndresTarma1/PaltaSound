package example.nucleus

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Iconos de barra lateral con contorno redondeado y chevron direccional:
 * la variante abrir apunta hacia el contenido y la variante cerrar hacia el borde.
 */
internal val SidebarLeftOpenIcon: ImageVector by lazy {
    buildSidebarIcon("SidebarLeftOpen", mirrored = false, open = true)
}
internal val SidebarLeftCloseIcon: ImageVector by lazy {
    buildSidebarIcon("SidebarLeftClose", mirrored = false, open = false)
}
internal val SidebarRightOpenIcon: ImageVector by lazy {
    buildSidebarIcon("SidebarRightOpen", mirrored = true, open = true)
}
internal val SidebarRightCloseIcon: ImageVector by lazy {
    buildSidebarIcon("SidebarRightClose", mirrored = true, open = false)
}

private fun buildSidebarIcon(name: String, mirrored: Boolean, open: Boolean): ImageVector {
    fun x(value: Float) = if (mirrored) 24f - value else value
    val chevronOuter = if (open) 4.8f else 7.6f
    val chevronTip = if (open) 7.6f else 4.8f
    return ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.9f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(x(6f), 4.5f)
            lineTo(x(18f), 4.5f)
            curveTo(x(19.38f), 4.5f, x(20.5f), 5.62f, x(20.5f), 7f)
            lineTo(x(20.5f), 17f)
            curveTo(x(20.5f), 18.38f, x(19.38f), 19.5f, x(18f), 19.5f)
            lineTo(x(6f), 19.5f)
            curveTo(x(4.62f), 19.5f, x(3.5f), 18.38f, x(3.5f), 17f)
            lineTo(x(3.5f), 7f)
            curveTo(x(3.5f), 5.62f, x(4.62f), 4.5f, x(6f), 4.5f)
            close()
            moveTo(x(9f), 4.5f)
            lineTo(x(9f), 19.5f)
            moveTo(x(chevronOuter), 8.8f)
            lineTo(x(chevronTip), 12f)
            lineTo(x(chevronOuter), 15.2f)
        }
    }.build()
}
