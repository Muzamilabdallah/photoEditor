package io.github.photoforge.canvas

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Rect
import io.github.photoforge.domain.EditorColors
import org.junit.Assert.assertEquals
import org.junit.Test

class DrawingAccessibilityTest {

    private fun bounds(vararg points: Pair<Float, Float>) =
        strokeBounds(points.map { (x, y) -> Offset(x, y) })

    @Test
    fun `label names colour, area and position`() {
        val sunRay = bounds(0.8f to 0.1f, 0.9f to 0.2f)
        assertEquals(
            "Yellow drawing, top right, 1 of 6",
            drawingAccessibilityLabel(EditorColors.Yellow, sunRay, 1, 6),
        )
    }

    @Test
    fun `bounds wrap every point of the stroke`() {
        assertEquals(
            Rect(0.1f, 0.2f, 0.7f, 0.9f),
            bounds(0.4f to 0.2f, 0.1f to 0.5f, 0.7f to 0.9f, 0.3f to 0.3f),
        )
    }

    @Test
    fun `area covers all nine regions`() {
        fun at(x: Float, y: Float) = area(bounds(x to y))
        assertEquals("top left", at(0.1f, 0.1f))
        assertEquals("top", at(0.5f, 0.1f))
        assertEquals("top right", at(0.9f, 0.1f))
        assertEquals("left", at(0.1f, 0.5f))
        assertEquals("center", at(0.5f, 0.5f))
        assertEquals("right", at(0.9f, 0.5f))
        assertEquals("bottom left", at(0.1f, 0.9f))
        assertEquals("bottom", at(0.5f, 0.9f))
        assertEquals("bottom right", at(0.9f, 0.9f))
    }

    @Test
    fun `area uses the middle of the stroke, not its first point`() {
        // Starts top-left, ends bottom-right: the stroke crosses the middle.
        assertEquals("center", area(bounds(0.05f to 0.05f, 0.95f to 0.95f)))
    }

    @Test
    fun `every palette colour is named after itself`() {
        val expected = listOf("black", "white", "red", "orange", "yellow", "green", "blue", "purple")
        assertEquals(expected, EditorColors.Palette.map(::nearestColorName))
    }

    @Test
    fun `greys and pink get their own words`() {
        assertEquals("gray", nearestColorName(Color(0xFF808080)))
        assertEquals("pink", nearestColorName(Color(0xFFFF69B4)))
    }

    @Test
    fun `custom colours get the plain word people would use`() {
        assertEquals("red", nearestColorName(Color(0xFFE53935)))   // a material red
        assertEquals("blue", nearestColorName(Color(0xFF1E3A8A)))  // a navy
        assertEquals("green", nearestColorName(Color(0xFF2E7D32))) // a dark green
    }
}
