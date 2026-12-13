# Changelog

All notable changes to this project are documented here.
The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and the project uses [Semantic Versioning](https://semver.org/) (pre-1.0: minor versions may break the API).

## [Unreleased]

## [0.2.1] — 2026-12-13

### Fixed
- **TalkBack now announces freehand drawings.** Each stroke is read as its
  colour, roughly where it is on the photo and which one it is, for example
  "Yellow drawing, top right, 1 of 6". Before, strokes were skipped, so a
  screen-reader user couldn't tell they were there. Drawings stay
  announce-only: they can't be selected or moved, so there's no action.

## [0.2.0] — 2026-12-08

**The library is now PhotoForge, on Maven Central.**
`io.github.photoforge:photoforge-core` and `io.github.photoforge:photoforge-ui`
replace JitPack's `com.github.Muzamilabdallah.photoEditor:photoeditor-core` /
`photoeditor-ui-default`, and the Kotlin package `com.muzamil.photoeditor` is
now `io.github.photoforge` (find-and-replace your imports). The JitPack
coordinates still build for 0.2.0 only, then stop being maintained.

**Breaking.** Element coordinates and sizes changed meaning, so this is a
new minor version. Saved editor state from 0.1.x is discarded on restore
(the editor starts empty) rather than restored to the wrong place.

### Changed
- **Everything is relative to the photo.** Text, emoji and shape positions
  are now fractions of the bitmap (they were fractions of the preview
  container), and every size — font, emoji, shape box, stroke width — is a
  fraction of the bitmap's shorter side (they were sp or bitmap pixels).
  Edits no longer drift on rotation, window resize or restore, and a given
  stroke or text size looks the same on every photo.
- **The preview shows the whole photo** (`ContentScale.Fit`, letterboxed)
  instead of cropping it, so nothing is exported that wasn't visible while
  editing. Elements stay inside the photo. Shape outlines are the same
  thickness on screen and in the file.
- Renamed to make the unit change a compile error rather than a silent one:
  `Text.fontSize` → `fontSizeRatio`, `Emoji.size` → `sizeRatio`,
  `Drawing`/`Shape.strokeWidth` → `strokeWidthRatio`,
  `EditorState.textSize` → `textSizeRatio`,
  `EditorState.drawingStrokeWidth` → `drawingStrokeWidthRatio`,
  `ShapeToolState.strokeWidthPx` → `strokeWidthRatio`. The matching
  `PhotoEditorState.update…` parameters take ratios (`Float`) instead of
  `TextUnit`/pixels. `ShapeToolPanel.onStrokeWidthChanged` now reports a ratio.
- Built-in size sliders show unitless levels (ratio × 1000) instead of sp/px.
- `addText` now uses the text size default (`updateTextStyle(sizeRatio = …)`);
  it used to ignore it.

### Added
- **Demo APK on every GitHub Release** (`photoforge-demo-<version>.apk`), and
  a "Try it with a sample photo" option in the demo app, so you can try the
  editor without building anything or picking a photo.
- **Accessibility:** TalkBack can find and select every text, emoji and shape
  on the canvas (each is a labelled button, e.g. "Text: Hello"); the photo is
  labelled; bottom tabs are no longer read twice; emoji grid cells say what
  they do; top-bar buttons have 48dp touch targets.
- **Baseline Profile** shipped in both AARs, so apps using PhotoForge open the
  editor and run its first gestures without JIT warm-up.
- Screenshot tests for the canvas and the built-in panels (Roborazzi), checked
  in CI.
- API reference (Dokka) on GitHub Pages for each release, and inside the
  javadoc jars on Maven Central.
- The public API is locked down: both libraries compile with Kotlin's
  explicit API mode, and a binary-compatibility baseline (`api/*.api`) is
  checked in CI, so no API change ships unnoticed.
- Published to Maven Central (signed), with a tag-triggered release workflow
  that also creates the GitHub Release from this file. See RELEASING.md.
- **Suspend export API on `PhotoEditorState`** that returns a `Result` instead
  of setting UI state: `export(context, destination, format): Result<Uri>`,
  `exportTo(stream, format)` (e.g. for uploads, no file), and
  `renderBitmap()`. Cancelling the caller cancels the export (cancellation
  is never reported as a failure).
- `ExportFormat` (`Jpeg(quality)`, `Png`, `Webp(quality, lossless)`), using
  the non-deprecated WebP encoders on API 30+.
- Typed errors: `EditorError` (`NoImage`, `OutOfMemory`, `ExportFailed(cause)`),
  carried by `EditorException` in failed results; `clearError()`.
- `renderEdits(bitmap, elements)`: renders an edit without any UI, e.g. in a
  `Worker` or a test.
- Undo/redo now records moves, rotations, scales and style changes; one
  gesture or slider drag is one step. New `PhotoEditorState.commitPendingChanges()`
  for custom continuous controls.

### Fixed
- The selected element's action pill (and `selectedElementBounds`) follows
  the photo when the canvas changes size, e.g. after the keyboard closes; it
  used to stay where the photo had been.
- **Multi-line text is exported** (it used to be drawn as one line), and
  long text wraps at 90% of the image width in both the preview and the file.
  Lines are centred; Arabic and other right-to-left text lays out RTL; font
  weights are exact on API 28+.
- `loadImage` with a different image no longer keeps the previous photo's
  overlays and undo history. Loading into an empty editor (process-death
  restore) still keeps the restored edits; `keepEdits` overrides either way.
- Hardware bitmaps are accepted everywhere: `loadImage` copies them to
  software, and the exporter was verified on a device not to crash on them
  (the old warning was out of date).
- Strokes drawn over a text/emoji/shape show over it on screen, as in the export.
- New elements never reuse a `zIndex` after a delete.
- Saved emoji sit at the same height as on screen.
- In Draw mode a stroke can start on top of an element instead of dragging it.

### Changed (export)
- `PhotoEditorState.saveEditedImage(context, destination, format)` takes an
  `ExportFormat` instead of `quality` + `Bitmap.CompressFormat`, and
  `EditorState.error` is an `EditorError` instead of an English string.
- `Context.saveEditedImage(...)` takes `destination, format: ExportFormat`,
  returns the saved `Uri` and throws on failure.
- The library no longer writes to Logcat.

### Removed
- `Context.saveEditedImage`'s `containerSize` parameter, and the
  "Preview not ready" save error: export no longer needs a laid-out preview.
- `EditorState.previewScaleFactor`, which was never written or read.
- Repository hygiene: `.idea/` is no longer tracked; issue/PR templates added.

## [0.1.1]

- Current published version (JitPack: `com.github.Muzamilabdallah`).

[Unreleased]: https://github.com/Muzamilabdallah/photoEditor/compare/0.2.1...HEAD
[0.2.1]: https://github.com/Muzamilabdallah/photoEditor/compare/0.2.0...0.2.1
[0.2.0]: https://github.com/Muzamilabdallah/photoEditor/compare/0.1.1...0.2.0
[0.1.1]: https://github.com/Muzamilabdallah/photoEditor/releases/tag/0.1.1
