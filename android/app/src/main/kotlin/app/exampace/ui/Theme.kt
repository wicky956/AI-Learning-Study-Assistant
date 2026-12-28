package app.exampace.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Light = lightColorScheme(
    background = Color(0xFFF8FAFC),
    onBackground = Color(0xFF0F172A),
    surface = Color(0xFFF8FAFC),
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFE2E8F0),
    onSurfaceVariant = Color(0xFF475569),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color.White,
    surfaceContainer = Color.White,
    surfaceContainerHigh = Color.White,
    surfaceContainerHighest = Color(0xFFE2E8F0),
    outline = Color(0xFF94A3B8),
    outlineVariant = Color(0xFFE2E8F0),
    error = Color(0xFFB91C1C),
)

private val Dark = darkColorScheme(
    background = Color(0xFF0B1220),
    onBackground = Color(0xFFE2E8F0),
    surface = Color(0xFF0B1220),
    onSurface = Color(0xFFE2E8F0),
    surfaceVariant = Color(0xFF1E293B),
    onSurfaceVariant = Color(0xFFA3B1C6),
    surfaceContainerLowest = Color(0xFF131C2E),
    surfaceContainerLow = Color(0xFF131C2E),
    surfaceContainer = Color(0xFF131C2E),
    surfaceContainerHigh = Color(0xFF1A2540),
    surfaceContainerHighest = Color(0xFF1E293B),
    outline = Color(0xFF64748B),
    outlineVariant = Color(0xFF26324A),
)

/** Right and wrong are also told apart by words, never by colour alone. */
val rightColor @Composable get() = if (isSystemInDarkTheme()) Color(0xFF6EE7B7) else Color(0xFF047857)

/** Colors that open with levels. They change the look only, never what the student can do. */
enum class AppColor(
    val title: String,
    val level: Int,
    private val strong: Long,
    private val soft: Long,
    private val deep: Long,
    private val pale: Long,
) {
    BLUE("Blue", 1, 0xFF1D4ED8, 0xFFDBE6FE, 0xFF1E3A8A, 0xFF93B4FD),
    GREEN("Green", 2, 0xFF047857, 0xFFD1FAE5, 0xFF064E3B, 0xFF6EE7B7),
    PURPLE("Purple", 3, 0xFF6D28D9, 0xFFEDE9FE, 0xFF4C1D95, 0xFFC4B5FD),
    ORANGE("Orange", 4, 0xFFB45309, 0xFFFEF3C7, 0xFF78350F, 0xFFFCD34D),
    PINK("Pink", 5, 0xFFBE185D, 0xFFFCE7F3, 0xFF831843, 0xFFF9A8D4),
    ;

    fun scheme(dark: Boolean): ColorScheme = if (dark) {
        Dark.copy(
            primary = Color(pale), onPrimary = Color(0xFF0B1220),
            primaryContainer = Color(deep), onPrimaryContainer = Color(soft),
            secondaryContainer = Color(deep), onSecondaryContainer = Color(soft),
        )
    } else {
        Light.copy(
            primary = Color(strong), onPrimary = Color.White,
            primaryContainer = Color(soft), onPrimaryContainer = Color(deep),
            secondaryContainer = Color(soft), onSecondaryContainer = Color(deep),
        )
    }

    companion object {
        fun of(name: String) = entries.firstOrNull { it.name == name } ?: BLUE
    }
}

@Composable
fun ExamPaceTheme(color: AppColor = AppColor.BLUE, content: @Composable () -> Unit) =
    MaterialTheme(colorScheme = color.scheme(isSystemInDarkTheme()), content = content)
