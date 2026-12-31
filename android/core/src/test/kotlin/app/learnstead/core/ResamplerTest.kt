package app.learnstead.core

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ResamplerTest {
    private fun tone(hertz: Int, rate: Int) = FloatArray(rate) { sin(2 * PI * hertz * it / rate).toFloat() }
    private fun FloatArray.inPieces(resampler: Resampler, size: Int) = asList().chunked(size).flatMap { resampler.next(it.toFloatArray()).asList() }

    @Test
    fun aToneStaysTheSame() {
        for (rate in listOf(44_100, 48_000, 8_000, 22_050)) {
            val made = tone(440, rate).inPieces(Resampler(rate, 16_000), 1_000)
            assertTrue(made.size in 15_950..16_000, "$rate gives ${made.size}")
            val right = tone(440, 16_000)
            assertTrue((100 until made.size - 100).all { abs(made[it] - right[it]) < 0.02 }, "$rate")
        }
    }

    @Test
    fun whatDoesNotFitIsLeftOut() {
        val made = tone(12_000, 44_100).inPieces(Resampler(44_100, 16_000), 777)
        assertTrue(made.drop(100).dropLast(100).all { abs(it) < 0.05 })
    }

    @Test
    fun theSizeOfThePiecesDoesNotMatter() {
        val large = tone(300, 44_100).inPieces(Resampler(44_100, 16_000), 4_096)
        val small = tone(300, 44_100).inPieces(Resampler(44_100, 16_000), 100)
        assertEquals(large.size, small.size)
        assertTrue(large.zip(small).all { (a, b) -> abs(a - b) < 0.0001 })
    }
}
