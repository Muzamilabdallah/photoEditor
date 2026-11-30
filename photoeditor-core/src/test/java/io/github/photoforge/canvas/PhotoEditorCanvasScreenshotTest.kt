package io.github.photoforge.canvas

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.photoforge.domain.EditorShape
import io.github.photoforge.state.PhotoEditorState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Screenshot tests for the editing surface. Record with
 * `./gradlew :photoeditor-core:recordRoborazziDebug`; CI runs
 * `verifyRoborazziDebug` and fails on any visible change.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = RobolectricDeviceQualifiers.Pixel7)
class PhotoEditorCanvasScreenshotTest {

    private fun shot(name: String, content: @Composable () -> Unit) =
        captureRoboImage("src/test/screenshots/canvas_$name.png", ScreenshotOptions, content)

    /** A 1200×900 checkerboard: landscape, so Fit letterboxes it top and bottom. */
    private fun checkerboard(): Bitmap {
        val bmp = Bitmap.createBitmap(1200, 900, Bitmap.Config.ARGB_8888)
        val light = android.graphics.Color.rgb(200, 220, 240)
        val dark = android.graphics.Color.rgb(90, 140, 190)
        for (y in 0 until 900) for (x in 0 until 1200) {
            bmp.setPixel(x, y, if ((x / 100 + y / 100) % 2 == 0) light else dark)
        }
        return bmp
    }

    private fun editedState(select: Boolean): PhotoEditorState =
        PhotoEditorState(CoroutineScope(Dispatchers.Unconfined)).apply {
            loadImage(checkerboard())
            updateTextStyle(color = Color.Black)
            val text = addText("Hello", Offset(0.7f, 0.25f))
            addEmoji("🔥")
            updateShapeTool(shape = EditorShape.Circle, color = Color.Red)
            addShape()
            updateElementTransform(editorState.elements.last().id, 0.25f, 0.7f, 0f, 1f)
            updateDrawingStyle(color = Color.Black, strokeWidthRatio = 0.01f)
            startDrawing(Offset(0.5f, 0.1f))
            continueDrawing(listOf(Offset(0.95f, 0.45f)))
            finishDrawing()
            if (select) selectElement(text)
        }

    @Composable
    private fun Canvas(state: PhotoEditorState) {
        Box(Modifier.size(360.dp, 560.dp)) {
            PhotoEditorCanvas(state = remember { state }, modifier = Modifier.size(360.dp, 560.dp))
        }
    }

    @Test
    fun emptyCanvas() = shot("empty") {
        Canvas(PhotoEditorState(CoroutineScope(Dispatchers.Unconfined)))
    }

    @Test
    fun allElementTypes_fitLetterboxed() = shot("all_elements") { Canvas(editedState(select = false)) }

    @Test
    fun selectedElement_showsChrome() = shot("selected_text") { Canvas(editedState(select = true)) }
}

/** Tolerates sub-pixel anti-aliasing noise between machines (macOS vs Linux CI). */
internal val ScreenshotOptions = RoborazziOptions(
    compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0.01f),
)
