package app.learnstead.focus

import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

enum class Phase { READY, FOCUS, FOCUS_DONE, BREAK, BREAK_DONE }

/** [endsAt] is null while the timer is paused, and [leftMillis] then says what is left. */
data class Focus(
    val phase: Phase = Phase.READY,
    val minutes: Int = 25,
    val endsAt: Long? = null,
    val leftMillis: Long = 0,
    /** What the last session added, for the result. */
    val studied: Int = 0,
) {
    val active get() = phase == Phase.FOCUS || phase == Phase.BREAK
    fun left(now: Long): Long = (endsAt?.let { it - now } ?: leftMillis).coerceAtLeast(0)
}

/**
 * Study for a while, then rest. It remembers when the time ends and not how much has passed,
 * so it stays right while the app is closed. [saved] keeps it when Android ends the app.
 */
class FocusTimer(private val saved: SharedPreferences? = null, private val now: () -> Long = System::currentTimeMillis) {
    private val state = MutableStateFlow(load())
    val focus: StateFlow<Focus> = state

    fun start(minutes: Int) = begin(Phase.FOCUS, minutes)
    fun rest() = begin(Phase.BREAK, if (state.value.minutes >= 45) 10 else 5, state.value.minutes)

    private fun begin(phase: Phase, length: Int, minutes: Int = length) = set(Focus(phase, minutes, now() + length * MINUTE))

    fun pause() {
        val f = state.value
        if (f.active && f.endsAt != null) set(f.copy(endsAt = null, leftMillis = f.left(now())))
    }

    fun resume() {
        val f = state.value
        if (f.active && f.endsAt == null) set(f.copy(endsAt = now() + f.leftMillis, leftMillis = 0))
    }

    /** Ends a session early. Returns the full minutes that count. */
    fun stop(): Int {
        val f = state.value
        val done = if (f.phase == Phase.FOCUS) (f.minutes - (f.left(now()) + MINUTE - 1) / MINUTE).toInt().coerceIn(0, f.minutes) else 0
        set(if (done > 0) Focus(Phase.FOCUS_DONE, f.minutes, studied = done) else Focus(minutes = f.minutes))
        return done
    }

    fun close() = set(Focus(minutes = state.value.minutes))

    /** Moves on when the time is over. Returns the minutes of a session that has just ended, once. */
    fun check(): Int {
        val f = state.value
        if (!f.active || f.endsAt == null || now() < f.endsAt) return 0
        if (f.phase == Phase.BREAK) {
            set(Focus(Phase.BREAK_DONE, f.minutes))
            return 0
        }
        set(Focus(Phase.FOCUS_DONE, f.minutes, studied = f.minutes))
        return f.minutes
    }

    fun millisLeft() = state.value.left(now())

    private fun set(focus: Focus) {
        state.value = focus
        saved?.edit {
            putString("phase", focus.phase.name)
            putInt("minutes", focus.minutes)
            putLong("endsAt", focus.endsAt ?: 0)
            putLong("left", focus.leftMillis)
            putInt("studied", focus.studied)
        }
    }

    private fun load(): Focus {
        val phase = Phase.entries.firstOrNull { it.name == saved?.getString("phase", null) } ?: return Focus()
        return Focus(phase, saved!!.getInt("minutes", 25), saved.getLong("endsAt", 0).takeIf { it > 0 }, saved.getLong("left", 0), saved.getInt("studied", 0))
    }

    private companion object { const val MINUTE = 60_000L }
}
