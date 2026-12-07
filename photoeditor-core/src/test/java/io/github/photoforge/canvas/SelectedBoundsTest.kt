package io.github.photoforge.canvas

import android.graphics.Bitmap
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import io.github.photoforge.state.PhotoEditorState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * selectedElementBounds is in canvas pixels, so it must follow the photo when
 * the canvas changes size (e.g. the keyboard opens and closes) even though the
 * element itself doesn't change.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SelectedBoundsTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `bounds follow the photo when the canvas resizes`() {
        val state = PhotoEditorState(CoroutineScope(Dispatchers.Unconfined)).apply {
            loadImage(Bitmap.createBitmap(400, 300, Bitmap.Config.ARGB_8888)) // landscape: letterboxed
            selectElement(addText("Hello"))
        }
        var height by mutableStateOf(450.dp)
        compose.setContent {
            PhotoEditorCanvas(state = state, modifier = Modifier.size(360.dp, height))
        }
        compose.waitForIdle()
        assertNotNull(state.selectedElementBounds)
        val tall = state.selectedElementBounds!!

        height = 350.dp // the letterbox offset shrinks by (450 - 350) / 2 = 50dp
        compose.waitForIdle()
        val short = state.selectedElementBounds!!

        val shiftPx = with(compose.density) { 50.dp.toPx() }
        assertEquals("centre moves up with the photo", tall.center.y - shiftPx, short.center.y, 2f)
        assertEquals(tall.width, short.width, 1f)
    }
}
