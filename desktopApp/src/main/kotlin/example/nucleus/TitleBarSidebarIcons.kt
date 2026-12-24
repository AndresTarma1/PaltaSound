package example.nucleus

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/** Icono de barra lateral con contorno redondeado y chevron hacia el borde. */
internal val SidebarLeftIcon: ImageVector by lazy { buildSidebarIcon("SidebarLeft", mirrored = false) }
internal val SidebarRightIcon: ImageVector by lazy { buildSidebarIcon("SidebarRight", mirrored = true) }

private fun buildSidebarIcon(name: String, mirrored: Boolean): ImageVector {
    fun x(value: Float) = if (mirrored) 24f - value else value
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
            moveTo(x(7.3f), 9.8f)
            lineTo(x(5.3f), 12f)
            lineTo(x(7.3f), 14.2f)
        }
    }.build()
}
