package app.learnstead.ui

import android.content.SharedPreferences
import androidx.activity.compose.LocalActivity
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import androidx.core.view.WindowCompat
import app.learnstead.R
import app.learnstead.sound.Sound

enum class LightMode(val label: String) { PHONE("As phone"), LIGHT("Light"), DARK("Dark") }

/** Light or dark, as chosen on this phone. It is about the screen, not the student, so it stays out of the study data. */
class LightChoice(private val saved: SharedPreferences? = null) {
    var mode by mutableStateOf(LightMode.entries.firstOrNull { it.name == saved?.getString(KEY, null) } ?: LightMode.PHONE)
        private set

    fun choose(new: LightMode) {
        mode = new
        saved?.edit { putString(KEY, new.name) }
    }

    private companion object { const val KEY = "mode" }
}

val LocalLight = staticCompositionLocalOf { LightChoice() }

/** True when the app shows its dark colors now. Use it instead of the phone's own setting. */
@Composable
fun isDark(): Boolean = when (LocalLight.current.mode) {
    LightMode.PHONE -> isSystemInDarkTheme()
    LightMode.LIGHT -> false
    LightMode.DARK -> true
}

/** The clock and the battery at the top stay readable when the app is not in the phone's own mode. */
@Composable
fun BarIcons(dark: Boolean) {
    val window = LocalActivity.current?.window ?: return
    SideEffect {
        WindowCompat.getInsetsController(window, window.decorView).run {
            isAppearanceLightStatusBars = !dark
            isAppearanceLightNavigationBars = !dark
        }
    }
}

/** One tap changes between light and dark. */
@Composable
fun LightButton() {
    val choice = LocalLight.current
    val dark = isDark()
    CornerButton(if (dark) R.drawable.ic_sun else R.drawable.ic_moon, if (dark) "Switch to light mode" else "Switch to dark mode") { choice.choose(if (dark) LightMode.LIGHT else LightMode.DARK) }
}

/** A round button in the corner of a main page. */
@Composable
fun CornerButton(@DrawableRes icon: Int, label: String, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val sounds = LocalSounds.current
    Box(
        Modifier.size(40.dp).clip(CircleShape).background(colors.primaryContainer).clickable(role = Role.Button) {
            sounds.play(Sound.TAP, 0)
            onClick()
        },
        Alignment.Center,
    ) {
        Icon(painterResource(icon), label, Modifier.size(20.dp), tint = colors.primary)
    }
}
