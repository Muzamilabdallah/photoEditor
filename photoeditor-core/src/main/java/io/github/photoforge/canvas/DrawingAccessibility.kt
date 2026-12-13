package io.github.photoforge.canvas

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color

/**
 * What a screen reader announces for a freehand stroke: its colour, roughly
 * where it sits, and which one it is, e.g. "Yellow drawing, top right, 1 of 6".
 * A bare "drawing" tells someone who can't see the canvas nothing, and several
 * strokes would all sound the same.
 *
 * [bounds] is the stroke's [strokeBounds]; [position] is 1-based among the
 * canvas's drawings in paint order; [count] is how many there are.
 */
internal fun drawingAccessibilityLabel(
    color: Color,
    bounds: Rect,
    position: Int,
    count: Int,
): String {
    val colour = nearestColorName(color).replaceFirstChar { it.uppercase() }
    return "$colour drawing, ${area(bounds)}, $position of $count"
}

/**
 * The box around a stroke's points, in bitmap ratios, found in one pass.
 * Both the label and the stroke's accessibility area are built from it, so
 * a long stroke is scanned once, not once per use.
 */
internal fun strokeBounds(points: List<Offset>): Rect {
    if (points.isEmpty()) return Rect(0.5f, 0.5f, 0.5f, 0.5f)
    var left = Float.POSITIVE_INFINITY
    var top = Float.POSITIVE_INFINITY
    var right = Float.NEGATIVE_INFINITY
    var bottom = Float.NEGATIVE_INFINITY
    for (p in points) {
        if (p.x < left) left = p.x
        if (p.x > right) right = p.x
        if (p.y < top) top = p.y
        if (p.y > bottom) bottom = p.y
    }
    return Rect(left, top, right, bottom)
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
 * Where a stroke sits, as one of nine areas of the image ("top left",
 * "top", … "center", … "bottom right"), from the middle of its [bounds].
 * Bounds are bitmap ratios, so this doesn't depend on the screen.
 */
internal fun area(bounds: Rect): String {
    val cx = bounds.center.x
    val cy = bounds.center.y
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
