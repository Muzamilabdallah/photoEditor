package io.github.photoforge.ui

import android.graphics.Bitmap
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.photoforge.domain.EditorColors
import io.github.photoforge.domain.EditorHistoryState
import io.github.photoforge.domain.EditorShape
import io.github.photoforge.domain.ShapeToolState
import io.github.photoforge.state.PhotoEditorState
import io.github.photoforge.state.rememberPhotoEditorState
import io.github.photoforge.ui.components.EditorTopBar
import io.github.photoforge.ui.emojitool.EmojiToolPanel
import io.github.photoforge.ui.shapetool.ShapeToolPanel
import io.github.photoforge.ui.theme.PhotoEditorTheme
import io.github.photoforge.ui.theme.darkPhotoEditorColors
import io.github.photoforge.ui.theme.lightPhotoEditorColors
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Screenshot tests for the built-in UI. Record with
 * `./gradlew :photoeditor-ui-default:recordRoborazziDebug`; CI runs
 * `verifyRoborazziDebug` and fails on any visible change.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = RobolectricDeviceQualifiers.Pixel7)
class BuiltInUiScreenshotTest {

    private val options = RoborazziOptions(
        // Tolerates sub-pixel anti-aliasing noise between machines (macOS vs Linux CI).
        compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0.01f),
    )

    private fun shot(name: String, content: @Composable () -> Unit) =
        captureRoboImage("src/test/screenshots/ui_$name.png", options, content)

    @Composable
    private fun Themed(dark: Boolean, content: @Composable () -> Unit) =
        PhotoEditorTheme(colors = if (dark) darkPhotoEditorColors() else lightPhotoEditorColors(), content = content)

    // ── Panels ────────────────────────────────────────────────────────────────

    @Composable
    private fun ShapePanel(state: ShapeToolState) = ShapeToolPanel(
        state = state,
        onShapeSelected = {}, onColorSelected = {}, onStrokeWidthChanged = {},
        onFilledChanged = {}, onDone = {}, onDismiss = {},
    )

    @Test
    fun shapePanel_light() = shot("shape_panel_light") {
        Themed(dark = false) { ShapePanel(ShapeToolState()) }
    }

    @Test
    fun shapePanel_dark_filledHeart() = shot("shape_panel_dark") {
        Themed(dark = true) {
            ShapePanel(ShapeToolState(EditorShape.Heart, EditorColors.Yellow, 0.02f, isFilled = true))
        }
    }

    @Test
    fun emojiPanel_light() = shot("emoji_panel_light") {
        Themed(dark = false) { EmojiToolPanel(onEmojiSelected = {}, onDismiss = {}) }
    }

    @Test
    fun emojiPanel_dark() = shot("emoji_panel_dark") {
        Themed(dark = true) { EmojiToolPanel(onEmojiSelected = {}, onDismiss = {}) }
    }

    @Composable
    private fun TopBar(history: EditorHistoryState) = EditorTopBar(
        historyState = history,
        onConfirm = {}, onUndo = {}, onRedo = {},
        onAddImage = {}, onClose = {},
        windowInsets = WindowInsets(0),
    )

    @Test
    fun topBar_undoAvailable() = shot("top_bar_light") {
        Themed(dark = false) { TopBar(EditorHistoryState(canUndo = true, canRedo = false)) }
    }

    @Test
    fun topBar_dark_rtl() = shot("top_bar_dark_rtl") {
        Themed(dark = true) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                TopBar(EditorHistoryState(canUndo = true, canRedo = true))
            }
        }
    }

    // ── Whole editor ─────────────────────────────────────────────────────────

    @Test
    fun editor_emptyState() = shot("editor_empty") {
        PhotoEditor(state = rememberPhotoEditorState(), onPickImage = {}, colors = lightPhotoEditorColors())
    }

    @Test
    fun editor_selectedText_showsStylePanelAndPill() = shot("editor_selected_text") {
        val state = rememberPhotoEditorState()
        LaunchedEffect(Unit) { state.setUpEdit() }
        PhotoEditor(state = state, onPickImage = {}, onClose = {}, colors = darkPhotoEditorColors())
    }

    /** A 1200×900 checkerboard with a text (selected), an emoji and a shape. */
    private fun PhotoEditorState.setUpEdit() {
        val bmp = Bitmap.createBitmap(1200, 900, Bitmap.Config.ARGB_8888)
        val light = android.graphics.Color.rgb(200, 220, 240)
        val dark = android.graphics.Color.rgb(90, 140, 190)
        for (y in 0 until 900) for (x in 0 until 1200) {
            bmp.setPixel(x, y, if ((x / 100 + y / 100) % 2 == 0) light else dark)
        }
        loadImage(bmp)
        updateElementTransform(addEmoji("🎉"), 0.25f, 0.7f, 0f, 1f)
        updateShapeTool(shape = EditorShape.Star, color = Color.Red)
        updateElementTransform(addShape(), 0.75f, 0.7f, 0f, 1f)
        updateTextStyle(color = Color.White)
        selectElement(addText("Hello", Offset(0.5f, 0.3f)))
    }
}
