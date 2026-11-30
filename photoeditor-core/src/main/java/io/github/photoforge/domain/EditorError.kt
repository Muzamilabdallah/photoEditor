package io.github.photoforge.domain

/**
 * Why an editor operation failed, as a type rather than a message, so apps can
 * react programmatically and show their own (localised) text.
 *
 * Exposed on `EditorState.error` by `PhotoEditorState.saveEditedImage`; the
 * suspend `export…` functions return it inside their failed `Result` as an
 * [EditorException].
 */
public sealed interface EditorError {
    /** There is no image loaded to export. */
    public data object NoImage : EditorError

    /** Not enough memory to render the full-resolution result. */
    public data object OutOfMemory : EditorError

    /** Encoding or writing the file failed; [cause] has the details. */
    public data class ExportFailed(val cause: Throwable) : EditorError
}

/** The exception carried by a failed export `Result`; [error] says what went wrong. */
public class EditorException(public val error: EditorError) :
    Exception(error.toString(), (error as? EditorError.ExportFailed)?.cause)
