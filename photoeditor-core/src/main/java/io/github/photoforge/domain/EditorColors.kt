package io.github.photoforge.domain

import androidx.compose.ui.graphics.Color

/**
 * The editor's default drawing palette — shared by the built-in tool panels
 * and available to custom UIs so both offer the same colors.
 */
public object EditorColors {
    public val Black: Color = Color.Black
    public val White: Color = Color.White
    public val Red: Color = Color.Red
    public val Orange: Color = Color(0xFFFF9800)
    public val Yellow: Color = Color.Yellow
    public val Green: Color = Color(0xFF4CAF50)
    public val Blue: Color = Color.Blue
    public val Purple: Color = Color(0xFF673AB7)

    /** All palette colors, in display order. */
    public val Palette: List<Color> = listOf(
        Black, White, Red, Orange, Yellow, Green, Blue, Purple,
    )
}
