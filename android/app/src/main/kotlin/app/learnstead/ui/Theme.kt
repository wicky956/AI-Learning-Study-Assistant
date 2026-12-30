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

private val Light = lightColorScheme(
    background = Color(0xFFFBF7F2),
    onBackground = Color(0xFF16181D),
    surface = Color(0xFFFBF7F2),
    onSurface = Color(0xFF16181D),
    surfaceVariant = Color(0xFFF0E9E0),
    onSurfaceVariant = Color(0xFF575B65),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color.White,
    surfaceContainer = Color.White,
    surfaceContainerHigh = Color.White,
    surfaceContainerHighest = Color(0xFFF0E9E0),
    outline = Color(0xFF8E919A),
    outlineVariant = Color(0xFFECE4DA),
    error = Color(0xFFB91C1C),
)

private val Dark = darkColorScheme(
    background = Color(0xFF0F0F0F),
    onBackground = Color(0xFFF1F1F3),
    surface = Color(0xFF0F0F0F),
    onSurface = Color(0xFFF1F1F3),
    surfaceVariant = Color(0xFF2E2D2C),
    onSurfaceVariant = Color(0xFFB5B2AE),
    surfaceContainerLowest = Color(0xFF1C1C1C),
    surfaceContainerLow = Color(0xFF1C1C1C),
    surfaceContainer = Color(0xFF1C1C1C),
    surfaceContainerHigh = Color(0xFF242424),
    surfaceContainerHighest = Color(0xFF2E2D2C),
    outline = Color(0xFF7D7A76),
    outlineVariant = Color(0xFF353433),
)

/** Right and wrong are also told apart by words, never by colour alone. */
val rightColor @Composable get() = if (isSystemInDarkTheme()) Color(0xFF6EE7B7) else Color(0xFF047857)

/** Lexend was drawn to make reading easier. It carries titles, buttons and labels, and longer text stays in the phone's font. */
@OptIn(ExperimentalTextApi::class)
private val Lexend = FontFamily(
    listOf(FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold).map { weight ->
        Font(R.font.lexend, weight, variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)))
    },
)

private val Type = Typography().run {
    fun TextStyle.lexend() = copy(fontFamily = Lexend, letterSpacing = 0.sp)
    copy(
        displayMedium = displayMedium.lexend(), headlineMedium = headlineMedium.lexend(), headlineSmall = headlineSmall.lexend(),
        titleLarge = titleLarge.lexend(), titleMedium = titleMedium.lexend(), titleSmall = titleSmall.lexend(),
        labelLarge = labelLarge.lexend(), labelMedium = labelMedium.lexend(),
    )
}

private val RoundShapes = Shapes(small = RoundedCornerShape(12.dp), medium = RoundedCornerShape(18.dp), large = RoundedCornerShape(24.dp))

/** Colors that open with levels. They change the look only, never what the student can do. */
enum class AppColor(
    val title: String,
    val level: Int,
    /** Behind white text, on buttons and at the top of pages. */
    val vivid: Long,
    /** Text and lines on a light page. */
    private val strong: Long,
    /** Text and lines on a dark page. */
    private val pale: Long,
    private val soft: Long,
    private val deep: Long,
) {
    ORANGE("Orange", 1, 0xFFF3541A, 0xFFC2380A, 0xFFFF8F63, 0xFFFFE3D6, 0xFF5C2310),
    GREEN("Green", 2, 0xFF0F9D63, 0xFF0B7A4B, 0xFF5EE0A8, 0xFFD3F5E5, 0xFF0B4A30),
    PURPLE("Purple", 3, 0xFF6A46FE, 0xFF5430D8, 0xFFB3A0FF, 0xFFE8E2FF, 0xFF35228A),
    BLUE("Blue", 4, 0xFF1753D7, 0xFF1753D7, 0xFF93B4FD, 0xFFDBE6FE, 0xFF173A85),
    PINK("Pink", 5, 0xFFD73986, 0xFFB8246C, 0xFFFF94C4, 0xFFFFE0EF, 0xFF6E1845),
    ;

    fun scheme(dark: Boolean): ColorScheme = if (dark) {
        Dark.copy(
            primary = Color(pale), onPrimary = Color(0xFF1A0D08),
            primaryContainer = Color(deep), onPrimaryContainer = Color(soft),
            secondaryContainer = Color(deep), onSecondaryContainer = Color(soft),
            tertiary = Color(vivid), onTertiary = Color.White,
        )
    } else {
        Light.copy(
            primary = Color(strong), onPrimary = Color.White,
            primaryContainer = Color(soft), onPrimaryContainer = Color(deep),
            secondaryContainer = Color(soft), onSecondaryContainer = Color(deep),
            tertiary = Color(vivid), onTertiary = Color.White,
        )
    }

    companion object {
        fun of(name: String) = entries.firstOrNull { it.name == name } ?: ORANGE
    }
}

/** The strong color of the app, always with white on it. */
val ColorScheme.vivid get() = tertiary

@Composable
fun LearnsteadTheme(color: AppColor = AppColor.ORANGE, content: @Composable () -> Unit) {
    PacePart.use(LocalContext.current)
    MaterialTheme(color.scheme(isSystemInDarkTheme()), shapes = RoundShapes, typography = Type, content = content)
}
