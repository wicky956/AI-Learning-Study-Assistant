package app.learnstead.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.learnstead.R
import app.learnstead.core.TeachStyle

private val Light = lightColorScheme(
    background = Color(0xFFF4F8F5),
    onBackground = Color(0xFF17261F),
    surface = Color(0xFFF4F8F5),
    onSurface = Color(0xFF17261F),
    surfaceVariant = Color(0xFFDDEEE5),
    onSurfaceVariant = Color(0xFF53645C),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color.White,
    surfaceContainer = Color.White,
    surfaceContainerHigh = Color.White,
    surfaceContainerHighest = Color(0xFFDDEEE5),
    outline = Color(0xFF7F8F87),
    outlineVariant = Color(0xFFDCE5DF),
    error = Color(0xFFB3352B),
)

private val Dark = darkColorScheme(
    background = Color(0xFF0E1512),
    onBackground = Color(0xFFEDF4F0),
    surface = Color(0xFF0E1512),
    onSurface = Color(0xFFEDF4F0),
    surfaceVariant = Color(0xFF26332D),
    onSurfaceVariant = Color(0xFFA9B8B0),
    surfaceContainerLowest = Color(0xFF19221E),
    surfaceContainerLow = Color(0xFF19221E),
    surfaceContainer = Color(0xFF19221E),
    surfaceContainerHigh = Color(0xFF202B26),
    surfaceContainerHighest = Color(0xFF26332D),
    outline = Color(0xFF75857D),
    outlineVariant = Color(0xFF2D3A34),
    error = Color(0xFFFF9C92),
)

/** Right and wrong are also told apart by words, never by colour alone. */
val rightColor @Composable get() = if (isSystemInDarkTheme()) Color(0xFF6EE7B7) else Color(0xFF047857)

/** Lexend was drawn to make reading easier. */
@OptIn(ExperimentalTextApi::class)
internal val Lexend = FontFamily(
    listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold).map { weight ->
        Font(R.font.lexend, weight, variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)))
    },
)

private val Type = Typography().run {
    /** [size] is measured on common study apps. Lexend is wide, so it needs a little less than other fonts. */
    fun TextStyle.lexend(size: Float) = copy(fontFamily = Lexend, letterSpacing = 0.sp, fontSize = size.sp, lineHeight = (size * 1.36f).sp)
    copy(
        displayMedium = displayMedium.lexend(38f), headlineMedium = headlineMedium.lexend(24f), headlineSmall = headlineSmall.lexend(21f),
        titleLarge = titleLarge.lexend(19f), titleMedium = titleMedium.lexend(15f), titleSmall = titleSmall.lexend(13.5f),
        labelLarge = labelLarge.lexend(13f), labelMedium = labelMedium.lexend(10.5f), labelSmall = labelSmall.lexend(10f),
        bodyLarge = bodyLarge.lexend(14.5f), bodyMedium = bodyMedium.lexend(13f), bodySmall = bodySmall.lexend(11.5f),
    )
}

private val RoundShapes = Shapes(small = RoundedCornerShape(11.dp), medium = RoundedCornerShape(14.dp), large = RoundedCornerShape(18.dp))

/** The yellow of every main button, as if it was marked with chalk. */
private val Yellow = Color(0xFFFFC928)

/** Boards that open with points. They change the look only, never what the student can do. */
enum class AppColor(
    val title: String,
    val level: Int,
    /** The face of the board. Chalk is readable on all of them. */
    val board: Long,
    /** Text and lines on a light page. */
    private val strong: Long,
    /** Text and lines on a dark page. */
    private val pale: Long,
    private val soft: Long,
    private val deep: Long,
) {
    GREEN("Green board", 1, 0xFF1F5143, 0xFF17604A, 0xFF86D9B4, 0xFFDDEEE5, 0xFF1D3D32),
    BLUE("Blue board", 2, 0xFF1F3F63, 0xFF1D5490, 0xFF9CC4F5, 0xFFDFEAF7, 0xFF1E3450),
    PURPLE("Purple board", 3, 0xFF3B2F5E, 0xFF584299, 0xFFC3B4F2, 0xFFE9E4F6, 0xFF33294F),
    PINK("Plum board", 4, 0xFF5B2A44, 0xFF8E3565, 0xFFF0AECB, 0xFFF6E3EC, 0xFF4A2438),
    BLACK("Slate board", 5, 0xFF1F2C33, 0xFF33505E, 0xFFA9C6D3, 0xFFE0E9ED, 0xFF26363F),
    ;

    fun scheme(dark: Boolean): ColorScheme = if (dark) {
        Dark.copy(
            primary = Color(pale), onPrimary = Color(0xFF0E1512),
            primaryContainer = Color(deep), onPrimaryContainer = Color(soft),
            secondaryContainer = Color(deep), onSecondaryContainer = Color(soft),
            tertiary = Yellow, onTertiary = ButtonInk,
        )
    } else {
        Light.copy(
            primary = Color(strong), onPrimary = Color.White,
            primaryContainer = Color(soft), onPrimaryContainer = Color(deep),
            secondaryContainer = Color(soft), onSecondaryContainer = Color(deep),
            tertiary = Yellow, onTertiary = ButtonInk,
        )
    }

    companion object {
        /** Null when the student chose none, and then the board of the way to teach is used. */
        fun of(name: String) = entries.firstOrNull { it.name == name }
    }
}

private val ButtonInk = Color(0xFF17261F)

private val Chalk = FontFamily(Font(R.font.patrick_hand))

/** How the class looks for one way to teach. The layout is the same for all of them. */
@Immutable
class ClassLook(
    val style: TeachStyle,
    val board: Color,
    /** The wood around the board, or null for a plain one. */
    val wood: Color?,
    val font: FontFamily,
    /** The chalk font is smaller than it says, so other fonts are made smaller. */
    val type: Float,
    /** How large Pace is. With 0 there is no picture of Pace. */
    val pace: Float,
)

/** The three looks: a school board, a plain board, and a dark one for adults. */
fun lookOf(style: TeachStyle, color: AppColor?): ClassLook = when (style) {
    TeachStyle.YOUNG -> ClassLook(style, Color((color ?: AppColor.GREEN).board), Color(0xFFE3B071), Chalk, 1f, 1f)
    TeachStyle.STUDENT -> ClassLook(style, if (color == null) Color(0xFF1B4A3E) else Color(color.board), null, Lexend, 0.8f, 0.7f)
    TeachStyle.ADULT -> ClassLook(style, Color((color ?: AppColor.BLACK).board), null, Lexend, 0.8f, 0f)
}

val LocalLook = staticCompositionLocalOf { lookOf(TeachStyle.YOUNG, null) }

/** The color of the main buttons. */
val ColorScheme.vivid get() = tertiary

@Composable
fun LearnsteadTheme(style: TeachStyle = TeachStyle.YOUNG, color: AppColor? = null, content: @Composable () -> Unit) {
    PacePart.use(LocalContext.current)
    CompositionLocalProvider(LocalLook provides lookOf(style, color)) {
        MaterialTheme((color ?: AppColor.GREEN).scheme(isSystemInDarkTheme()), shapes = RoundShapes, typography = Type, content = content)
    }
}
