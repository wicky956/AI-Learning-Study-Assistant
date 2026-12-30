package app.learnstead.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class DrawingTest {
    private fun steps(items: List<String>) = Drawing.of("steps", "Digestion", emptyList(), items, emptyList())

    @Test
    fun everyShapeIsDrawnWhenItsWordsFit() {
        val pairs = listOf("one", "two", "three")
        listOf(
            Drawing.of("compare", "T", listOf("a", "b"), pairs, pairs),
            Drawing.of("parts", "T", listOf("whole"), pairs, pairs),
            Drawing.of("steps", "T", emptyList(), pairs, emptyList()),
            Drawing.of("cycle", "T", emptyList(), pairs, emptyList()),
            Drawing.of("timeline", "T", emptyList(), pairs, pairs),
            Drawing.of("graph", "T", listOf("time", "speed"), listOf("rise"), emptyList()),
            Drawing.of("formula", "T", listOf("v = s / t"), listOf("v is the speed"), emptyList()),
            Drawing.of("tree", "T", listOf("group"), pairs, pairs),
        ).forEachIndexed { i, drawing ->
            assertEquals(Shape.entries[i], assertNotNull(drawing).shape)
            assertEquals("T", drawing.inWords.take(1))
        }
    }

    @Test
    fun drawingsThatWouldNotFitAreLeftOut() {
        assertNull(Drawing.of("photo", "T", emptyList(), listOf("a", "b", "c"), emptyList()))
        assertNull(steps(listOf("a", "b")))
        assertNull(steps(List(6) { "step $it" }))
        assertNull(steps(listOf("a", " ", "c")))
        assertNull(steps(listOf("a", "x".repeat(65), "c")))
        assertNull(Drawing.of("compare", "T", listOf("a", "b"), listOf("1", "2"), listOf("1")))
        assertNull(Drawing.of("graph", "T", listOf("time", "speed"), listOf("zigzag"), emptyList()))
    }

    @Test
    fun screenReadersHearTheWholeDrawing() {
        assertEquals("Digestion. In order: mouth, stomach, gut.", steps(listOf("mouth", "stomach", "gut"))!!.inWords)
        assertEquals("Speed. Sideways: time. Upwards: speed. The curve: rises and then stays the same.", Drawing.of("graph", "Speed", listOf("time", "speed"), listOf("level_off"), emptyList())!!.inWords)
    }

    @Test
    fun ageAndClassDecideTheStyle() {
        assertEquals(TeachStyle.YOUNG, TeachStyle.of(13, Stage.CLASS_9))
        assertEquals(TeachStyle.STUDENT, TeachStyle.of(16, Stage.CLASS_11))
        assertEquals(TeachStyle.STUDENT, TeachStyle.of(19, Stage.UNIVERSITY))
        assertEquals(TeachStyle.ADULT, TeachStyle.of(19, Stage.WORK))
        assertEquals(TeachStyle.ADULT, TeachStyle.of(25, Stage.UNIVERSITY))
        // Younger students keep their style, whatever they learn for.
        assertEquals(TeachStyle.YOUNG, TeachStyle.of(13, Stage.MYSELF))
    }
}
