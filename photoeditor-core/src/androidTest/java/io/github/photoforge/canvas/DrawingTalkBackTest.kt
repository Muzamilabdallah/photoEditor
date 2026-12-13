package io.github.photoforge.canvas

import android.graphics.Bitmap
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.core.view.ViewCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.photoforge.state.PhotoEditorState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * What TalkBack can actually reach, read from the real accessibility tree.
 *
 * Android leaves out a node that is completely covered by a later sibling,
 * so a label can exist in the Compose semantics tree and still never be
 * announced. Robolectric doesn't model that, hence a device test.
 */
@RunWith(AndroidJUnit4::class)
class DrawingTalkBackTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun drawingsDontHideThePhotoOtherDrawingsOrElements() {
        // UiAutomation reads the tree the way an accessibility service does.
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        val state = PhotoEditorState(CoroutineScope(Dispatchers.Main)).apply {
            loadImage(Bitmap.createBitmap(400, 300, Bitmap.Config.ARGB_8888))
        }
        compose.runOnUiThread {
            state.addText("Hello", Offset(0.5f, 0.5f))
            state.updateDrawingStyle(color = Color.Yellow)
            state.startDrawing(Offset(0.8f, 0.1f))
            state.continueDrawing(listOf(Offset(0.9f, 0.2f)))
            state.finishDrawing()
            state.updateDrawingStyle(color = Color.Red)
            state.startDrawing(Offset(0.1f, 0.8f))
            state.continueDrawing(listOf(Offset(0.2f, 0.9f)))
            state.finishDrawing()
        }
        lateinit var hostView: View
        compose.setContent {
            hostView = LocalView.current
            PhotoEditorCanvas(state = state, modifier = Modifier.fillMaxSize())
        }
        compose.waitForIdle()
        forceComposeAccessibilityOn(hostView)
        compose.waitForIdle()

        val expected = listOf(
            "Photo being edited",
            "Text: Hello",
            "Yellow drawing, top right, 1 of 2",
            "Red drawing, bottom left, 2 of 2",
        )
        // The tree arrives asynchronously; give it a few seconds.
        var labels = emptyList<String>()
        val deadline = System.currentTimeMillis() + 5_000
        while (System.currentTimeMillis() < deadline) {
            labels = automation.rootInActiveWindow?.let(::labelsUnder).orEmpty()
            if (labels.containsAll(expected)) break
            Thread.sleep(200)
        }
        expected.forEach {
            assertTrue("TalkBack can't reach \"$it\"; it gets $labels", it in labels)
        }
    }

    /**
     * Compose builds accessibility nodes only while a real service such as
     * TalkBack is running, and UiAutomation doesn't count as one. Flip its
     * testing switch so the check doesn't depend on the device's settings.
     */
    private fun forceComposeAccessibilityOn(view: View) = compose.runOnUiThread {
        val delegate = ViewCompat.getAccessibilityDelegate(view) ?: error("no Compose delegate")
        delegate.javaClass.methods
            .first { it.name.startsWith("setAccessibilityForceEnabledForTesting") }
            .invoke(delegate, true)
        // Nudge Compose to re-send its tree now that it's on.
        view.invalidate()
        view.requestLayout()
    }

    private fun labelsUnder(node: AccessibilityNodeInfo): List<String> =
        listOfNotNull(node.contentDescription?.toString()) +
            (0 until node.childCount).flatMap { i -> node.getChild(i)?.let(::labelsUnder).orEmpty() }
}
