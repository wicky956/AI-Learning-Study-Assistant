package app.learnstead.core

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/** Brings sound to another rate, piece by piece. What the new rate cannot hold is filtered out, or it would come back as noise. */
class Resampler(from: Int, to: Int) {
    private val step = from.toDouble() / to
    private val cut = min(1.0, to.toDouble() / from)
    private val reach = ceil(HALF / cut).toInt()
    private var kept = FloatArray(reach)

    /** The place of the next new sample in [kept]. */
    private var at = reach.toDouble()

    fun next(samples: FloatArray): FloatArray {
        if (step == 1.0) return samples
        kept += samples
        val made = FloatArray(max(0, ceil((kept.size - reach - at) / step).toInt()))
        for (i in made.indices) {
            val middle = floor(at).toInt()
            var sum = 0.0
            var all = 0.0
            for (k in middle - reach + 1..middle + reach) {
                if (k !in kept.indices) continue
                val far = (at - k) * cut
                if (far <= -HALF || far >= HALF) continue
                val weight = WEIGHTS[(abs(far) * FINE).roundToInt()]
                sum += kept[k] * weight
                all += weight
            }
            made[i] = (sum / all).toFloat()
            at += step
        }
        val old = max(0, floor(at).toInt() - reach)
        kept = kept.copyOfRange(min(old, kept.size), kept.size)
        at -= old
        return made
    }

    private companion object {
        const val HALF = 8.0
        const val FINE = 1_024

        /** Worked out once, because a lecture needs it many million times. */
        val WEIGHTS = DoubleArray((HALF * FINE).toInt() + 1) {
            val far = it.toDouble() / FINE
            (if (it == 0) 1.0 else sin(PI * far) / (PI * far)) * (0.5 + 0.5 * cos(PI * far / HALF))
        }
    }
}
