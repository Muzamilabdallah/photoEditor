package io.github.photoforge.canvas

import android.graphics.Bitmap
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.unit.dp
import io.github.photoforge.domain.EditorShape
import io.github.photoforge.state.PhotoEditorState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Screen readers must be able to find, identify and select every element. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PhotoEditorCanvasSemanticsTest {

    @get:Rule
    val compose = createComposeRule()

    private val state = PhotoEditorState(CoroutineScope(Dispatchers.Unconfined)).apply {
        loadImage(Bitmap.createBitmap(400, 300, Bitmap.Config.ARGB_8888))
    }

    private fun show() = compose.setContent {
        PhotoEditorCanvas(state = state, modifier = Modifier.size(360.dp, 560.dp))
    }

    private val isButton = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)

    @Test
    fun `the photo is labelled`() {
        show()
        compose.onNodeWithContentDescription("Photo being edited").assertExists()
    }

    @Test
    fun `each element is one labelled button`() {
        state.addText("Hello", Offset(0.3f, 0.3f))
        state.addEmoji("🔥")
        state.addShape(EditorShape.Circle)
        show()

        compose.onNodeWithContentDescription("Text: Hello").assert(isButton)
        compose.onNodeWithContentDescription("Emoji 🔥").assert(isButton)
        compose.onNodeWithContentDescription("Circle shape").assert(isButton)
    }

    @Test
    fun `each drawing is announced with colour, area and position`() {
        state.updateDrawingStyle(color = androidx.compose.ui.graphics.Color.Yellow)
        state.startDrawing(Offset(0.8f, 0.1f))
        state.continueDrawing(listOf(Offset(0.9f, 0.2f)))
        state.finishDrawing()
        state.updateDrawingStyle(color = androidx.compose.ui.graphics.Color.Red)
        state.startDrawing(Offset(0.1f, 0.8f))
        state.continueDrawing(listOf(Offset(0.2f, 0.9f)))
        state.finishDrawing()
        show()

        compose.onNodeWithContentDescription("Yellow drawing, top right, 1 of 2").assertExists()
        compose.onNodeWithContentDescription("Red drawing, bottom left, 2 of 2").assertExists()
    }

    @Test
    fun `selecting through accessibility selects the element`() {
        val id = state.addText("Hello")
        show()
        val node = compose.onNodeWithContentDescription("Text: Hello")
        node.assertIsNotSelected()

        node.performSemanticsAction(SemanticsActions.OnClick)

        assertEquals(id, state.editorState.selectedElementId)
        node.assertIsSelected()
    }
}
