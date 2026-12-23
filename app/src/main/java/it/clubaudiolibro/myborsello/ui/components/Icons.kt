package it.clubaudiolibro.myborsello.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** Icone lineari con le estremità arrotondate. */
object AppIcons {
    private fun line(name: String, path: String, width: Float = 1.75f): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).addPath(
            pathData = addPathNodes(path),
            stroke = SolidColor(Color.Black),
            strokeLineWidth = width,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ).build()

    val movements = line("movimenti", "M7 4v16M3 8l4-4 4 4M17 20V4M13 16l4 4 4-4")
    val periodics = line("periodici", "M4 11a8 8 0 0 1 14-4l2 2M20 4v5h-5M20 13a8 8 0 0 1-14 4l-2-2M4 20v-5h5")
    val investments = line("investimenti", "M3 18l6-6 4 4 8-9M15 7h6v6")
    val other = line("altro", "M4 7h16M4 12h16M4 17h16")
    val plus = line("nuovo", "M12 5v14M5 12h14", 2f)
    val previous = line("precedente", "M15 5l-7 7 7 7")
    val next = line("successivo", "M9 5l7 7-7 7")
    val up = line("su", "M5 15l7-7 7 7")
    val down = line("giu", "M5 9l7 7 7-7")
    val delete = line("elimina", "M4 7h16M10 7V4h4v3M6 7l1 13h10l1-13M10 11v5M14 11v5")
    val lock = line("blocco", "M6 11h12v9H6zM8 11V8a4 4 0 0 1 8 0v3")
}
