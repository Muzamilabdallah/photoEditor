package io.github.photoforge.canvas

import androidx.compose.ui.graphics.Color
import io.github.photoforge.domain.EditElement

/**
 * What a screen reader announces for a freehand stroke: its colour, roughly
 * where it sits, and which one it is, e.g. "Yellow drawing, top right, 1 of 6".
 * A bare "drawing" tells someone who can't see the canvas nothing, and several
 * strokes would all sound the same.
 *
 * [position] is 1-based among the canvas's drawings in paint order; [count]
 * is how many there are.
 */
internal fun drawingAccessibilityLabel(
    drawing: EditElement.Drawing,
    position: Int,
    count: Int,
): String {
    val colour = nearestColorName(drawing.color).replaceFirstChar { it.uppercase() }
    return "$colour drawing, ${drawing.area()}, $position of $count"
}

/**
 * A plain colour word for [color], by hue, the way people name colours, so
 * custom swatches still read naturally: navy reads as "blue", a material red
 * as "red", hot pink as "pink". Greys go by brightness.
 */
internal fun nearestColorName(color: Color): String {
    val r = color.red
    val g = color.green
    val b = color.blue
    val max = maxOf(r, g, b)
    val min = minOf(r, g, b)
    val delta = max - min
    val saturation = if (max == 0f) 0f else delta / max
    if (max < 0.15f) return "black"
    if (saturation < 0.15f) {
        return when {
            max < 0.3f -> "black"
            max > 0.85f -> "white"
            else -> "gray"
        }
    }
    val hue = when (max) {
        r -> 60f * (((g - b) / delta) % 6f)
        g -> 60f * ((b - r) / delta + 2f)
        else -> 60f * ((r - g) / delta + 4f)
    }.let { if (it < 0f) it + 360f else it }
    return when {
        hue < 15f || hue >= 345f -> "red"
        hue < 45f -> "orange"
        hue < 70f -> "yellow"
        hue < 170f -> "green"
        hue < 255f -> "blue"
        hue < 300f -> "purple"
        else -> "pink"
    }
}

/**
 * Where the stroke sits, as one of nine areas of the image ("top left",
 * "top", … "center", … "bottom right"), from the middle of its bounding box.
 * Points are bitmap ratios, so this doesn't depend on the screen.
 */
internal fun EditElement.Drawing.area(): String {
    if (points.isEmpty()) return "center"
    val cx = (points.minOf { it.x } + points.maxOf { it.x }) / 2f
    val cy = (points.minOf { it.y } + points.maxOf { it.y }) / 2f
    val column = when {
        cx < 1f / 3f -> "left"
        cx > 2f / 3f -> "right"
        else -> null
    }
    val row = when {
        cy < 1f / 3f -> "top"
        cy > 2f / 3f -> "bottom"
        else -> null
    }
    return when {
        row == null && column == null -> "center"
        row == null -> column!!
        column == null -> row
        else -> "$row $column"
    }
}
