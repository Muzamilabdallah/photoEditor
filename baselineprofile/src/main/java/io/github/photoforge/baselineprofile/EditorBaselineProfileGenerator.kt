package io.github.photoforge.baselineprofile

import android.content.Intent
import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Records the code paths of a typical edit in the demo app: open the editor
 * with a sample photo, add an emoji, a shape and a stroke, drag and resize,
 * undo/redo. The libraries keep only their own classes from the result.
 */
@RunWith(AndroidJUnit4::class)
class EditorBaselineProfileGenerator {

    @get:Rule
    val rule = BaselineProfileRule()

    @Test
    fun generate() = rule.collect(packageName = "com.muzamil.photoeditor") {
        pressHome()
        startActivityAndWait(
            Intent().setClassName(packageName, "$packageName.MainActivity")
                .putExtra("photoforge.sample", true)
        )
        device.waitForIdle()
        val photo = device.wait(Until.findObject(By.desc("Photo being edited")), 5_000)
            ?: error("Editor didn't open with the sample photo")

        // Emoji: open the panel, pick the first one, drag it.
        device.tap(By.text("Emoji"))
        device.wait(Until.findObject(By.text("😀")), 3_000)?.click()
        device.wait(Until.findObject(By.descStartsWith("Emoji ")), 3_000)
            ?.drag(android.graphics.Point(photo.visibleBounds.left + 150, photo.visibleBounds.top + 150), 20)

        // Shape: open the panel, choose Circle, place it.
        device.tap(By.text("Shape"))
        device.tap(By.text("Circle"))
        device.tap(By.text("Done"))

        // Draw a couple of strokes across the photo.
        device.tap(By.text("Draw"))
        repeat(2) { i ->
            val b = photo.visibleBounds
            device.swipe(b.left + 60, b.top + 60 + i * 80, b.right - 60, b.bottom - 60 - i * 80, 40)
        }

        // Undo / redo.
        device.tap(By.desc("Undo"))
        device.tap(By.desc("Redo"))
        device.waitForIdle()
    }

    private fun UiDevice.tap(selector: androidx.test.uiautomator.BySelector) {
        wait(Until.findObject(selector), 3_000)?.click()
        waitForIdle()
    }
}
