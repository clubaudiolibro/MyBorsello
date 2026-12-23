package it.clubaudiolibro.myborsello.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import it.clubaudiolibro.myborsello.R

// Direzione "Marea": colori, caratteri e forme stanno tutti qui.

object Marea {
    val background = Color(0xFF0A1D22)
    val surface = Color(0xFF12343B)
    val divider = Color(0xFF1B4048)
    val text = Color(0xFFEAF3F2)
    val textDim = Color(0xFF9DB6B8)
    val textDimOnSurface = Color(0xFFA9C0C2)
    val accent = Color(0xFFFFB38A)
    val onAccent = Color(0xFF0A1D22)
    val positive = Color(0xFF8FE0D0)
    val forecast = Color(0xFF5F8085)
    val invested = Color(0xFF7FA0A4)

    val cardShape = RoundedCornerShape(22.dp)
    val margin = 24.dp
    val touch = 44.dp
}

/** Colore dei riquadri: nelle finestre di dialogo è un tono più chiaro, per staccare dal fondo. */
val LocalPanel = compositionLocalOf { Marea.surface }

fun categoryColor(hex: String): Color =
    runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(Marea.textDim)

val Sora = FontFamily(
    Font(R.font.sora_light, FontWeight.Light),
    Font(R.font.sora_regular, FontWeight.Normal),
    Font(R.font.sora_semibold, FontWeight.SemiBold),
)

object Type {
    private fun style(size: Int, weight: FontWeight = FontWeight.Normal, line: Float = 1.4f) = TextStyle(
        fontFamily = Sora,
        fontWeight = weight,
        fontSize = size.sp,
        lineHeight = (size * line).sp,
        color = Marea.text,
    )

    /** Cifre tutte della stessa larghezza: per le colonne di importi negli elenchi. */
    fun TextStyle.tabular() = copy(fontFeatureSettings = "tnum")

    val amountHuge = style(46, FontWeight.Light, 1.26f).copy(letterSpacing = (-2).sp)
    val amountCents = 24.sp
    val total = style(19, FontWeight.SemiBold)
    val screenTitle = style(15, FontWeight.SemiBold)
    val body = style(14)
    val strong = style(14, FontWeight.SemiBold)
    val caption = style(12)
    val bar = style(11)
}

@Composable
fun MyBorselloTheme(content: @Composable () -> Unit) {
    val colors = darkColorScheme(
        primary = Marea.accent,
        onPrimary = Marea.onAccent,
        primaryContainer = Marea.accent,
        onPrimaryContainer = Marea.onAccent,
        secondary = Marea.positive,
        onSecondary = Marea.onAccent,
        secondaryContainer = Marea.accent,
        onSecondaryContainer = Marea.onAccent,
        background = Marea.background,
        onBackground = Marea.text,
        surface = Marea.background,
        onSurface = Marea.text,
        surfaceVariant = Marea.surface,
        onSurfaceVariant = Marea.textDimOnSurface,
        surfaceContainer = Marea.surface,
        surfaceContainerHigh = Marea.surface,
        surfaceContainerHighest = Marea.surface,
        surfaceContainerLow = Marea.surface,
        inverseSurface = Marea.text,
        inverseOnSurface = Marea.background,
        inversePrimary = Marea.surface,
        outline = Marea.invested,
        outlineVariant = Marea.divider,
        error = Marea.accent,
    )
    val base = Typography()
    fun TextStyle.sora() = copy(fontFamily = Sora)
    val typography = Typography(
        headlineLarge = base.headlineLarge.sora(), headlineMedium = base.headlineMedium.sora(),
        headlineSmall = base.headlineSmall.sora(), titleLarge = base.titleLarge.sora(),
        titleMedium = base.titleMedium.sora(), titleSmall = base.titleSmall.sora(),
        bodyLarge = base.bodyLarge.sora(), bodyMedium = base.bodyMedium.sora(), bodySmall = base.bodySmall.sora(),
        labelLarge = base.labelLarge.sora(), labelMedium = base.labelMedium.sora(), labelSmall = base.labelSmall.sora(),
    )
    val shape = Marea.cardShape
    MaterialTheme(
        colorScheme = colors,
        typography = typography,
        shapes = Shapes(extraSmall = RoundedCornerShape(12.dp), small = shape, medium = shape, large = shape, extraLarge = shape),
        content = content,
    )
}
