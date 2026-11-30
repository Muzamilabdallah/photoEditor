package io.github.photoforge.state

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import io.github.photoforge.domain.EditElement
import io.github.photoforge.domain.EditorHistoryState
import io.github.photoforge.domain.EditorShape
import io.github.photoforge.domain.EditorState
import io.github.photoforge.domain.EditorTool
import io.github.photoforge.domain.nextZIndex
import io.github.photoforge.export.SaveDestination
import io.github.photoforge.export.ExportFormat
import io.github.photoforge.export.renderEdits
import io.github.photoforge.export.saveEditedImage
import io.github.photoforge.export.writeEditedImage
import io.github.photoforge.domain.EditorError
import io.github.photoforge.domain.EditorException
import io.github.photoforge.history.HistoryManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.OutputStream
import kotlin.coroutines.cancellation.CancellationException
import java.util.UUID

/**
 * Creates and remembers the editor's state holder, the Compose-idiomatic
 * entry point for hoisting editor state:
 * ```
 * val editorState = rememberPhotoEditorState()
 * PhotoEditor(state = editorState)
 * Button(onClick = { editorState.undo() }, enabled = editorState.canUndo) { ... }
 * ```
 *
 * The state is retained with [rememberSaveable] and a custom [Saver]:
 * elements, tool selection, and style defaults survive configuration changes
 * *and* process death. The background bitmap itself is deliberately not
 * saved (bitmaps are far too large for saved instance state) — the
 * `PhotoEditor` composable persists the picked image *uri* and re-decodes it
 * on restore. Undo/redo history is also not retained across recreation.
 */
@Composable
public fun rememberPhotoEditorState(): PhotoEditorState {
    val scope = rememberCoroutineScope()
    return rememberSaveable(saver = photoEditorStateSaver(scope)) {
        PhotoEditorState(scope)
    }
}

/**
 * Plain state holder for the photo editor. All UI state is exposed as
 * Compose snapshot state; every mutation goes through a method on this class.
 *
 * Create it with [rememberPhotoEditorState].
 */
@Stable
public class PhotoEditorState internal constructor(
    private val scope: CoroutineScope,
    initial: EditorState = EditorState(),
) {

    /** The complete editor state driving the UI. Read-only from outside. */
    public var editorState: EditorState by mutableStateOf(initial)
        private set

    public var canUndo: Boolean by mutableStateOf(false)
        private set

    public var canRedo: Boolean by mutableStateOf(false)
        private set

    /**
     * [canUndo] and [canRedo] bundled as one immutable value, for UIs that
     * take history availability as a single parameter (e.g. `EditorTopBar`).
     */
    public val historyState: EditorHistoryState by derivedStateOf {
        EditorHistoryState(canUndo = canUndo, canRedo = canRedo)
    }

    /** Location of the last successful save (uri string or file path), until acknowledged. */
    public var saveSuccess: String? by mutableStateOf(null)
        private set

    /**
     * On-screen bounding box of the selected element in canvas-container
     * pixels — the axis-aligned bounds of the element after scale and
     * rotation, reported live by the canvas. Null when nothing is selected
     * (or the canvas hasn't measured yet). Anchor contextual UI (selection
     * toolbars, handles drawn outside the canvas) to this rect; it tracks the
     * element through drags and transforms.
     */
    public var selectedElementBounds: Rect? by mutableStateOf(null)
        private set

    /**
     * True while a canvas gesture is in flight — a freehand stroke, or an
     * element drag/rotate/scale. Fade your editor chrome out while this is set
     * so nothing covers the image mid-gesture; it flips back to false as soon
     * as the finger lifts. Transient: not retained across process death.
     */
    public var isInteracting: Boolean by mutableStateOf(false)
        private set

    private val historyManager = HistoryManager().apply { initialize(initial.elements) }

    private inline fun update(transform: (EditorState) -> EditorState) {
        editorState = transform(editorState)
    }

    // ── Tool Selection ────────────────────────────────────────────────────────

    public fun selectTool(tool: EditorTool) {
        selectedElementBounds = null
        update { it.copy(currentTool = tool, selectedElementId = null) }
    }

    // ── Image ─────────────────────────────────────────────────────────────────

    /**
     * Shows [bitmap] in the editor.
     *
     * [keepEdits] decides what happens to the current elements, selection and
     * undo history. By default they are **kept when no image is loaded yet**
     * — the process-death restore case, where the elements come back from
     * saved state and you re-decode the same image — and **cleared when an
     * image is being replaced**, so a new photo never inherits the old one's
     * overlays. Pass it explicitly to override (e.g. `true` to keep overlays
     * on a re-filtered version of the same photo).
     *
     * Hardware bitmaps are copied to software ARGB_8888 first, so any decoded
     * bitmap works; [io.github.photoforge.image.decodeEditableBitmap] is
     * still the recommended way to decode (it also caps the size).
     */
    public fun loadImage(
        bitmap: Bitmap,
        keepEdits: Boolean = editorState.backgroundBitmap == null,
    ) {
        val editable = bitmap.toSoftwareBitmap()
        if (keepEdits) {
            update { it.copy(backgroundBitmap = editable) }
        } else {
            selectedElementBounds = null
            update {
                it.copy(backgroundBitmap = editable, elements = emptyList(), selectedElementId = null)
            }
            historyManager.initialize(emptyList())
            updateHistoryFlags()
        }
    }

    internal fun setInteracting(interacting: Boolean) {
        val ended = isInteracting && !interacting
        isInteracting = interacting
        // A drag / pinch / rotate is one undo step, committed when it ends.
        if (ended) commitIfChanged()
    }

    // ── Text ──────────────────────────────────────────────────────────────────

    /**
     * Adds a text element and returns its id, so callers can immediately
     * [selectElement] it (e.g. to open a style panel bound to the new text).
     */
    public fun addText(text: String, position: Offset = Offset(0.5f, 0.5f)): String {
        val element = EditElement.Text(
            text = text,
            offsetRatioX = position.x,
            offsetRatioY = position.y,
            color = editorState.textColor,
            fontSizeRatio = editorState.textSizeRatio,
            fontWeight = FontWeight.Bold,
            zIndex = editorState.elements.nextZIndex(),
        )
        addElement(element)
        return element.id
    }

    public fun updateTextContent(elementId: String, newText: String) {
        updateElement(elementId) { el ->
            if (el is EditElement.Text) el.copy(text = newText) else el
        }
        commitIfChanged()
    }

    /**
     * Updates the style for the next [addText]. [sizeRatio] is a fraction of
     * the image's shorter side (see [EditElement]).
     */
    public fun updateTextStyle(color: Color? = null, sizeRatio: Float? = null) {
        update {
            it.copy(
                textColor = color ?: it.textColor,
                textSizeRatio = sizeRatio ?: it.textSizeRatio,
            )
        }
    }

    /** Restyles the selected text; [fontSizeRatio] is a fraction of the image's shorter side. */
    public fun updateSelectedTextStyle(color: Color? = null, fontSizeRatio: Float? = null) {
        val id = editorState.selectedElementId ?: return
        updateElement(id) { el ->
            if (el is EditElement.Text) el.copy(
                color = color ?: el.color,
                fontSizeRatio = fontSizeRatio ?: el.fontSizeRatio,
            ) else el
        }
        // Colour taps are discrete; size comes from a slider and is committed
        // by commitPendingChanges() (or lazily, see commitIfChanged).
        if (color != null) commitIfChanged()
    }

    // ── Emoji ─────────────────────────────────────────────────────────────────

    /**
     * Adds an emoji element and returns its id, so callers can immediately
     * [selectElement] it (mirroring [addText], so a freshly placed emoji comes
     * up selected and ready to move/resize).
     */
    public fun addEmoji(emoji: String): String {
        val element = EditElement.Emoji(
            emoji = emoji,
            offsetRatioX = 0.5f,
            offsetRatioY = 0.5f,
            zIndex = editorState.elements.nextZIndex(),
        )
        addElement(element)
        return element.id
    }

    /** Resizes the selected emoji; [sizeRatio] is a fraction of the image's shorter side. */
    public fun updateSelectedEmojiSize(sizeRatio: Float) {
        val id = editorState.selectedElementId ?: return
        updateElement(id) { el ->
            if (el is EditElement.Emoji) el.copy(sizeRatio = sizeRatio) else el
        }
    }

    // ── Shape ─────────────────────────────────────────────────────────────────

    /**
     * Adds [shape] styled by the current [EditorState.shapeTool] and returns
     * its id, so callers can immediately [selectElement] it (mirroring
     * [addText]). Defaults to the tool's selected shape, so `addShape()` places
     * whatever the Shape panel shows.
     */
    public fun addShape(shape: EditorShape = editorState.shapeTool.selectedShape): String {
        val s = editorState
        val element = EditElement.Shape(
            kind = shape,
            color = s.shapeTool.selectedColor,
            strokeWidthRatio = s.shapeTool.strokeWidthRatio,
            filled = s.shapeTool.isFilled,
            zIndex = s.elements.nextZIndex(),
        )
        addElement(element)
        return element.id
    }

    /** Updates the Shape tool's pending style; nulls leave a field unchanged. */
    public fun updateShapeTool(
        shape: EditorShape? = null,
        color: Color? = null,
        strokeWidthRatio: Float? = null,
        filled: Boolean? = null,
    ) {
        update {
            it.copy(
                shapeTool = it.shapeTool.copy(
                    selectedShape = shape ?: it.shapeTool.selectedShape,
                    selectedColor = color ?: it.shapeTool.selectedColor,
                    strokeWidthRatio = strokeWidthRatio ?: it.shapeTool.strokeWidthRatio,
                    isFilled = filled ?: it.shapeTool.isFilled,
                )
            )
        }
    }

    public fun updateSelectedShapeStyle(
        color: Color? = null,
        strokeWidthRatio: Float? = null,
        filled: Boolean? = null,
    ) {
        val id = editorState.selectedElementId ?: return
        updateElement(id) { el ->
            if (el is EditElement.Shape) el.copy(
                color = color ?: el.color,
                strokeWidthRatio = strokeWidthRatio ?: el.strokeWidthRatio,
                filled = filled ?: el.filled,
            ) else el
        }
        if (color != null || filled != null) commitIfChanged()
    }

    // ── Drawing ───────────────────────────────────────────────────────────────

    public fun startDrawing(startPoint: Offset) {
        commitIfChanged()
        val s = editorState
        update {
            it.copy(
                elements = it.elements + EditElement.Drawing(
                    points = listOf(startPoint),
                    color = s.drawingColor,
                    strokeWidthRatio = s.drawingStrokeWidthRatio,
                    zIndex = s.elements.nextZIndex(),
                )
            )
        }
    }

    /**
     * Appends a batch of points to the in-progress drawing. Batched (one call
     * per drag event, including historical samples) so each gesture event
     * costs a single state update regardless of how many points it carries.
     */
    public fun continueDrawing(points: List<Offset>) {
        if (points.isEmpty()) return
        update { s ->
            val last = s.elements.lastOrNull() as? EditElement.Drawing ?: return@update s
            s.copy(elements = s.elements.dropLast(1) + last.copy(points = last.points + points))
        }
    }

    public fun finishDrawing() {
        commitIfChanged()
    }

    /**
     * Updates the style for the next freehand stroke. [strokeWidthRatio] is a
     * fraction of the image's shorter side (see [EditElement]).
     */
    public fun updateDrawingStyle(color: Color? = null, strokeWidthRatio: Float? = null) {
        update {
            it.copy(
                drawingColor = color ?: it.drawingColor,
                drawingStrokeWidthRatio = strokeWidthRatio ?: it.drawingStrokeWidthRatio,
            )
        }
    }

    public fun updateSelectedDrawingStyle(color: Color? = null, strokeWidthRatio: Float? = null) {
        val id = editorState.selectedElementId ?: return
        updateElement(id) { el ->
            if (el is EditElement.Drawing) el.copy(
                color = color ?: el.color,
                strokeWidthRatio = strokeWidthRatio ?: el.strokeWidthRatio,
            ) else el
        }
        if (color != null) commitIfChanged()
    }

    // ── Transform (drag / pinch / rotate) ────────────────────────────────────

    /**
     * Moves/rotates/scales an element. Called on every gesture frame, so it
     * does not push history itself: the gesture is committed as one undo step
     * when it ends (the canvas reports that via [isInteracting]). Callers
     * driving transforms programmatically should call [commitPendingChanges]
     * afterwards.
     */
    public fun updateElementTransform(
        id: String,
        offsetRatioX: Float,
        offsetRatioY: Float,
        rotation: Float,
        scale: Float,
    ) {
        updateElement(id) { el ->
            when (el) {
                is EditElement.Text -> el.copy(
                    offsetRatioX = offsetRatioX,
                    offsetRatioY = offsetRatioY,
                    rotation = rotation,
                    scale = scale.coerceIn(0.5f, 3f),
                )

                is EditElement.Emoji -> el.copy(
                    offsetRatioX = offsetRatioX,
                    offsetRatioY = offsetRatioY,
                    rotation = rotation,
                    scale = scale.coerceIn(0.5f, 3f),
                )

                is EditElement.Shape -> el.copy(
                    offsetRatioX = offsetRatioX,
                    offsetRatioY = offsetRatioY,
                    rotation = rotation,
                    scale = scale.coerceIn(0.5f, 5f),
                )

                is EditElement.Drawing -> el // drawings don't transform via gesture
            }
        }
    }

    // ── Selection ─────────────────────────────────────────────────────────────

    public fun selectElement(elementId: String) {
        commitIfChanged()
        if (editorState.selectedElementId != elementId.ifEmpty { null }) {
            // Stale bounds belong to the previous selection; the canvas
            // reports fresh ones on the next frame.
            selectedElementBounds = null
        }
        update { it.copy(selectedElementId = elementId.ifEmpty { null }) }
    }

    public fun deselectElement() {
        commitIfChanged()
        selectedElementBounds = null
        update { it.copy(selectedElementId = null) }
    }

    /** Called by the canvas whenever the selected element's screen bounds change. */
    internal fun reportSelectedElementBounds(bounds: Rect) {
        if (editorState.selectedElementId != null) selectedElementBounds = bounds
    }

    // ── Duplicate ─────────────────────────────────────────────────────────────

    /**
     * Duplicates [elementId] with all its style and transform, nudged
     * slightly down-right so the copy is visibly distinct, and returns the
     * new element's id (null if the id is unknown). Callers typically select
     * the returned id so contextual UI moves to the copy.
     */
    public fun duplicateElement(elementId: String): String? {
        val original = editorState.elements.firstOrNull { it.id == elementId } ?: return null
        val newId = UUID.randomUUID().toString()
        val newX = (original.offsetRatioX + DUPLICATE_NUDGE_RATIO).coerceAtMost(0.95f)
        val newY = (original.offsetRatioY + DUPLICATE_NUDGE_RATIO).coerceAtMost(0.95f)
        val zIndex = editorState.elements.nextZIndex()
        val copy = when (original) {
            is EditElement.Text -> original.copy(
                id = newId, offsetRatioX = newX, offsetRatioY = newY, zIndex = zIndex,
            )

            is EditElement.Emoji -> original.copy(
                id = newId, offsetRatioX = newX, offsetRatioY = newY, zIndex = zIndex,
            )

            is EditElement.Shape -> original.copy(
                id = newId, offsetRatioX = newX, offsetRatioY = newY, zIndex = zIndex,
            )

            is EditElement.Drawing -> original.copy(
                id = newId,
                zIndex = zIndex,
                points = original.points.map {
                    Offset(
                        (it.x + DUPLICATE_NUDGE_RATIO).coerceAtMost(1f),
                        (it.y + DUPLICATE_NUDGE_RATIO).coerceAtMost(1f),
                    )
                },
            )
        }
        addElement(copy)
        return newId
    }

    // ── Delete ────────────────────────────────────────────────────────────────

    public fun deleteElement(elementId: String) {
        commitIfChanged()
        if (editorState.selectedElementId == elementId) selectedElementBounds = null
        update {
            it.copy(
                elements = it.elements.filter { el -> el.id != elementId },
                selectedElementId = if (it.selectedElementId == elementId) null
                else it.selectedElementId,
            )
        }
        pushToHistory()
    }

    public fun deleteSelectedElement() {
        editorState.selectedElementId?.let { deleteElement(it) }
    }

    // ── Clear All ─────────────────────────────────────────────────────────────

    public fun clearAll() {
        commitIfChanged()
        selectedElementBounds = null
        update { it.copy(elements = emptyList(), selectedElementId = null) }
        pushToHistory()
    }

    // ── Undo / Redo ───────────────────────────────────────────────────────────

    /**
     * Commits any edits made since the last undo step — slider drags, or
     * transforms applied outside a canvas gesture — as one undo step. Call it
     * when a continuous control settles, e.g. from `Slider.onValueChangeFinished`.
     * No-op when nothing changed.
     */
    public fun commitPendingChanges(): Unit = commitIfChanged()

    public fun undo() {
        // Un-committed edits become their own step first, so undo reverts
        // exactly those instead of silently discarding them.
        commitIfChanged()
        historyManager.undo()?.let { elements ->
            selectedElementBounds = null
            update { it.copy(elements = elements, selectedElementId = null) }
            updateHistoryFlags()
        }
    }

    public fun redo() {
        // A pending edit is new work: committing it clears the redo stack
        // (standard behaviour) rather than letting redo overwrite it.
        commitIfChanged()
        historyManager.redo()?.let { elements ->
            selectedElementBounds = null
            update { it.copy(elements = elements, selectedElementId = null) }
            updateHistoryFlags()
        }
    }

    // ── Save ──────────────────────────────────────────────────────────────────

    /**
     * Renders the edit at the image's full resolution and returns a new
     * bitmap (the caller owns it; recycle when done). Uses the elements as
     * they are when called. Fails with [EditorError.NoImage] if no image is
     * loaded.
     */
    public suspend fun renderBitmap(): Result<Bitmap> {
        val (bitmap, elements) = snapshotForExport() ?: return noImage()
        return exportResult { withContext(Dispatchers.Default) { renderEdits(bitmap, elements) } }
    }

    /**
     * Renders the edit and saves it to [destination] in [format]. Returns the
     * saved image's uri (`content://` for gallery saves on API 29+, `file://`
     * otherwise), or a failure carrying an [EditorException]. Cancelling the
     * calling coroutine cancels the export. Does not touch [EditorState.isLoading]
     * or [EditorState.error] — it's for your own coroutine and UI.
     */
    public suspend fun export(
        context: Context,
        destination: SaveDestination = SaveDestination.Gallery(),
        format: ExportFormat = ExportFormat.Jpeg(),
    ): Result<Uri> {
        val (bitmap, elements) = snapshotForExport() ?: return noImage()
        return exportResult { context.saveEditedImage(bitmap, elements, destination, format) }
    }

    /**
     * Renders the edit and encodes it into [stream] in [format] — e.g. to
     * upload the bytes without writing a file. The stream is not closed.
     */
    public suspend fun exportTo(
        stream: OutputStream,
        format: ExportFormat = ExportFormat.Jpeg(),
    ): Result<Unit> {
        val (bitmap, elements) = snapshotForExport() ?: return noImage()
        return exportResult { writeEditedImage(bitmap, elements, stream, format) }
    }

    /**
     * Fire-and-forget save for simple UIs: runs [export] in the editor's
     * scope, sets [EditorState.isLoading] while it runs, then publishes the
     * location on [saveSuccess] or the reason on [EditorState.error]. Use
     * [export] instead when you need the result in your own coroutine or
     * want the save to outlive the editor screen.
     */
    public fun saveEditedImage(
        context: Context,
        destination: SaveDestination = SaveDestination.Gallery(),
        format: ExportFormat = ExportFormat.Jpeg(),
    ) {
        if (editorState.backgroundBitmap == null) {
            update { it.copy(error = EditorError.NoImage) }
            return
        }
        scope.launch {
            update { it.copy(isLoading = true, error = null) }
            export(context, destination, format).fold(
                onSuccess = { uri ->
                    update { it.copy(isLoading = false) }
                    saveSuccess = if (uri.scheme == "file") uri.path else uri.toString()
                },
                onFailure = { err ->
                    update { it.copy(isLoading = false, error = err.toEditorError()) }
                },
            )
        }
    }

    /** Clears [EditorState.error], e.g. once your UI has shown it. */
    public fun clearError() {
        update { it.copy(error = null) }
    }

    public fun clearSaveSuccess() {
        saveSuccess = null
    }

    // ── Private helpers ───────────────────────────────────────────────────────

    /** The image and elements as they are now, so later edits can't race the export. */
    private fun snapshotForExport(): Pair<Bitmap, List<EditElement>>? =
        editorState.backgroundBitmap?.let { it to editorState.elements }

    private fun <T> noImage(): Result<T> = Result.failure(EditorException(EditorError.NoImage))

    private fun addElement(element: EditElement) {
        commitIfChanged()
        update { it.copy(elements = it.elements + element) }
        pushToHistory()
    }

    private fun updateElement(id: String, transform: (EditElement) -> EditElement) {
        update { s ->
            s.copy(elements = s.elements.map { if (it.id == id) transform(it) else it })
        }
    }

    /** Pushes a history entry only if the elements differ from the last snapshot. */
    private fun commitIfChanged() {
        if (editorState.elements != historyManager.current) pushToHistory()
    }

    private fun pushToHistory() {
        historyManager.pushState(editorState.elements)
        updateHistoryFlags()
    }

    private fun updateHistoryFlags() {
        canUndo = historyManager.canUndo()
        canRedo = historyManager.canRedo()
    }

    private companion object {
        /**
         * Runs [block], turning failures into an [EditorException] result.
         * Cancellation is rethrown, never swallowed, so a cancelled caller
         * stops instead of seeing a "failed" result.
         */
        suspend fun <T> exportResult(block: suspend () -> T): Result<T> = try {
            Result.success(block())
        } catch (e: CancellationException) {
            throw e
        } catch (e: OutOfMemoryError) {
            Result.failure(EditorException(EditorError.OutOfMemory))
        } catch (e: Exception) {
            Result.failure(EditorException(EditorError.ExportFailed(e)))
        }

        fun Throwable.toEditorError(): EditorError =
            (this as? EditorException)?.error ?: EditorError.ExportFailed(this)

        fun Bitmap.toSoftwareBitmap(): Bitmap =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && config == Bitmap.Config.HARDWARE) {
                copy(Bitmap.Config.ARGB_8888, false)
            } else {
                this
            }

        /** How far a duplicate is offset from its source, as a fraction of the image. */
        const val DUPLICATE_NUDGE_RATIO = 0.03f
    }
}
