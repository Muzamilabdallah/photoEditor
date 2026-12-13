# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project

**PhotoForge** — a WhatsApp-style photo editor delivered as **two published Android libraries** plus a thin demo app. Built with Jetpack Compose. Kotlin 2.0.21, AGP 8.13.0, compileSdk 36, minSdk 24, Java 11 toolchain, Compose BOM 2024.09.00.

- `:photoeditor-core` — the UI-agnostic engine: canvas composable, element model, gestures, undo/redo, state holder, export. **No material3 dependency** — keep it that way; Mode A consumers must not inherit Material. Published as `io.github.photoforge:photoforge-core`; Android namespace `io.github.photoforge.core`.
- `:photoeditor-ui-default` — the optional built-in UI: tool panels, bottom nav, top bar, token-based theme. Depends on core via `api` (consumers get core types transitively). Published as `io.github.photoforge:photoforge-ui`; Android namespace `io.github.photoforge.uidefault`. (Module folders keep their old names.) **Dependency direction is one-way (`ui-default → core`), never the reverse.**
- `:app` — demo consumer with three sample screens: `DefaultUiSample` (Mode B, built-in UI), `CustomizedUiSample` (Mode B with custom emojis/swatches + `colorsFromMaterialTheme()` bridge), and `CustomUiSample` (Mode A, hand-rolled toolbar over core only — keep its imports core-only; it exists to prove the core API is sufficient).

The libraries use the Kotlin package root `io.github.photoforge.*`; the demo app keeps its own `com.muzamil.photoeditor` package and application id. AGP namespaces differ, so R classes don't collide, but `internal` visibility does NOT cross module boundaries: ui-default can only use core's public API.

Publishing: both library modules use the `com.vanniktech.maven.publish` plugin (Maven Central via the Central Portal; sources jar + empty javadoc jar). Group and version live in `gradle.properties` (`GROUP`, `VERSION_NAME`) — one version for both artifacts; project-level `group`/`version` are set from them so ui's POM pins core exactly. Signing happens only when a `signingInMemoryKey` property is present, so local/CI/JitPack builds publish unsigned to Maven local. JitPack builds (env `JITPACK=true`) keep the pre-rename coordinates (`com.github.Muzamilabdallah` / `photoeditor-core` / `photoeditor-ui-default`) for the 0.2.0 transition. Releases: push a tag equal to `VERSION_NAME` → `.github/workflows/release.yml` publishes and creates the GitHub Release; one-time setup and steps are in `RELEASING.md`. Validate locally with `./gradlew :photoeditor-core:publishToMavenLocal :photoeditor-ui-default:publishToMavenLocal` and check `~/.m2/repository/io/github/photoforge/`.

## Common commands

All commands use the Gradle wrapper at the repo root. (If `java` isn't on PATH, use Android Studio's JBR: `export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"`.)

- Build everything: `./gradlew :photoeditor-core:assembleDebug :photoeditor-ui-default:assembleDebug :app:assembleDebug`
- Install demo on device/emulator: `./gradlew :app:installDebug`
- Unit tests (JVM): `./gradlew :photoeditor-core:testDebugUnitTest` (the real test suite; ui-default and app have none of substance). Exporter tests (`export/RenderEditsTest`, `state/PhotoEditorExportTest`) use Robolectric `@GraphicsMode(NATIVE)` — real Skia pixels on the JVM.
- Device tests: `./gradlew :photoeditor-core:connectedDebugAndroidTest` (hardware-bitmap export and TalkBack reachability; needs a device)
- Run a single unit test class: `./gradlew :photoeditor-core:testDebugUnitTest --tests "io.github.photoforge.geometry.ImageGeometryTest"` (append `.methodName` for one test)
- Lint: `./gradlew :photoeditor-core:lintDebug :photoeditor-ui-default:lintDebug :app:lintDebug`
- Public API: `./gradlew apiCheck` (CI) / `./gradlew apiDump` after an **intended** API change — commit the `api/*.api` diff with it. Both libraries use `explicitApi()`: every public declaration needs an explicit `public` and return type. Adding a field to a public `data class` changes `copy`/`componentN` and so the API (see `docs/decisions/0001-public-data-classes.md`).
- Screenshots (Roborazzi over Robolectric native graphics): `./gradlew :photoeditor-core:verifyRoborazziDebug :photoeditor-ui-default:verifyRoborazziDebug` (CI). After an **intended** visual change, `recordRoborazziDebug` on the same modules and commit `src/test/screenshots/*.png`. Tests: core `canvas/PhotoEditorCanvasScreenshotTest`, ui `BuiltInUiScreenshotTest`. Unit-test compilation passes `-Xskip-metadata-version-check` because Roborazzi's jars are built with a newer Kotlin; library code isn't affected.
- Baseline Profile: `./gradlew :photoeditor-core:generateBaselineProfile :photoeditor-ui-default:generateBaselineProfile` with a device connected (API 33+, no root). `:baselineprofile`'s `EditorBaselineProfileGenerator` drives the demo app (launched with `EXTRA_SAMPLE_PHOTO`, finding controls by their accessibility labels) and each library keeps its own classes in `src/main/generated/baselineProfiles/`, shipped in the AAR. Re-generate after big changes to hot paths. Don't run `:baselineprofile:assemble` without a device.
- API docs: `./gradlew :dokkaGenerate` → `build/dokka/html` (both libraries); the javadoc jars on Central contain the same Dokka output.
- Clean: `./gradlew clean`

## Architecture

Single-Activity Compose app for editing a picked image by overlaying text, emojis, freehand drawings, and predefined shapes, then exporting the composite to MediaStore.

README.md documents consumer-facing install/wiring for both modes; THEMING.md documents the token system. Don't re-document those here.

### Data flow (Mode B)

`MainActivity`/`DefaultUiSample` (`:app` — owns photo picking and uri persistence) → `PhotoEditor` (public entry, ui-default `ui/PhotoEditor.kt` — theme + default state holder; **no picker**: consumers pass `bitmap` or wire `onPickImage`, nullable = hides pick affordances) → `EditorHostContent` (adapter, `ui/EditorHost.kt`) → `PhotoEditorScreen` (stateless; receives the canvas as a **slot** — core's `EditorCanvas` is `internal`, so the host injects the public `PhotoEditorCanvas(state)`).

Mode A consumers skip all of that and use core's public `PhotoEditorCanvas` (`canvas/PhotoEditorCanvas.kt`) — the editing surface alone, auto-wired to the state holder.

State is owned by `PhotoEditorState` (core, `state/PhotoEditorState.kt`), a plain Compose state holder created via `rememberPhotoEditorState()` — deliberately **not** an AAC ViewModel. It exposes `editorState`/`canUndo`/`canRedo`/`saveSuccess`/`selectedElementBounds`/`isInteracting` as snapshot state; all mutations go through its methods. `isInteracting` is true for as long as a canvas gesture is in flight (freehand stroke, or element drag/rotate/scale) — the canvas reports it, and UIs fade their chrome out while it's set so nothing covers the stroke. Retention across rotation/process death via custom `Saver` (`state/PhotoEditorStateSaver.kt`) — bitmap intentionally excluded (too large); persisting the image *uri* and re-decoding on restore is the consumer's job. Undo history is not retained.

### Shape tool state

`ShapeToolState` (core, `domain/ShapeToolState.kt`): `selectedShape`/`selectedColor`/`strokeWidthRatio`/`isFilled` — the pending style for the next shape, held in `EditorState.shapeTool` and mutated via `PhotoEditorState.updateShapeTool(...)`. `EditorTool.Shape` is a plain `data object` marker; the selected shape lives ONLY in `shapeTool.selectedShape` (single source of truth shared by built-in and custom UIs). `state.addShape()` (no args) places the tool's selected shape. `EditorShape` enum: Rect, Circle, Line, Triangle, Star, Heart, Arrow. `EditorColors` (core) is the 8-color shared palette.

### Element model (core, `domain/EditElement.kt`)

`EditElement` is sealed: `Text`, `Emoji`, `Drawing`, `Shape`. **Everything is relative to the source bitmap, never the screen** (0.2.0+; the class KDoc is the reference):

- **Positions** — `offsetRatioX`/`offsetRatioY` (element centre) and `Drawing.points` are fractions of the bitmap's width/height, `0f..1f`.
- **Sizes** — every other `…Ratio` field (`Text.fontSizeRatio`, `Emoji.sizeRatio`, `Shape.widthRatio`/`heightRatio`, `strokeWidthRatio` on `Drawing`/`Shape`, and the `EditorState`/`ShapeToolState` defaults) is a fraction of the bitmap's **shorter side** (`sizeUnit()` in `EditElement.kt`). One unit for both axes keeps circles round; relative to the photo means a value looks the same on any resolution.

Never store anything in sp, dp, container pixels or bitmap pixels. The built-in sliders show ratios ×1000 as unitless "levels" (`LevelsPerRatio` in ui-default's `EditorStylePanel.kt`).

`PhotoEditorStateSaver` writes `SAVE_FORMAT_VERSION` first; restore returns null (fresh editor) for any other version. **Bump it whenever a saved field's layout or meaning changes.**

### Rendering paths (two places, must stay in sync)

1. **On-screen preview** — core `canvas/EditorCanvas.kt` does all gesture handling. The image is shown whole (Fit, letterboxed); `geometry/ImageGeometry` computes its on-screen rect, and the image, the drawing gesture layer and every element are laid out in one box of exactly that rect — so inside it a bitmap ratio is just a fraction of the box, and screen sizes are `ratio × ImageGeometry.sizeUnitPx`. Text/emoji render at exact pixel sizes with `fontScale` pinned to 1 (`TextElementContent.kt`). Elements clamp to the image; `selectedElementBounds` is translated back to container pixels. Every element — drawings included — is painted in one loop in `inRenderOrder()` (`domain/RenderOrder.kt`, sorted by `zIndex`), the same order the exporter uses; each `Drawing` is its own non-interactive full-size `Canvas` layer, and a separate transparent gesture layer underneath handles freehand input and empty-canvas taps. New elements get `nextZIndex()` (max + 1), never `elements.size`. `DraggableElement` does rotation-compensated pan math. `Shape` renders via `ShapeElementContent.kt`, which draws paths from the public `EditorShapePaths` (also used by ui-default's shape chips and available to custom UIs).

2. **Export** — public pure `renderEdits(bitmap, elements)` in core `export/ImageExporter.kt` re-draws all elements onto an ARGB copy with `android.graphics.Canvas` (`ratio × bitmap size`, sizes `× shorter side`; no screen input at all), in `inRenderOrder()`. Text and emoji go through `textLayout()` (StaticLayout: centred lines, wrap at `TextWrapWidthRatio` of the image width, simple breaks, no hyphens, no font padding, fallback line spacing) — `TextElementContent` sets the **same** options on `BasicText`; change both together. `PhotoEditorState.export`/`exportTo`/`renderBitmap` wrap it in a `Result` (cancellation rethrown, failures as `EditorException(EditorError)`); `Context.saveEditedImage` renders, then writes via MediaStore (API 29+) or legacy public dir (<29). Its shape path builders mirror `EditorShapePaths` geometries around the origin.

**When adding or modifying an element type or its transform, update both rendering paths**, plus `PhotoEditorState.updateElementTransform` and the element's branch in `state/PhotoEditorStateSaver.kt`. When adding an `EditorShape` entry: `EditorShapePaths` (preview + chips) and `ImageExporter` (export) both need it; the panel grid picks it up automatically.

### History (undo/redo)

`history/HistoryManager` (core): snapshots of `List<EditElement>` in two deques, bounded at 50. Per-frame transforms and slider moves do **not** push history; `commitIfChanged()` pushes once, only when elements differ from `HistoryManager.current`. It runs at gesture end (`setInteracting(false)`), on discrete edits (swatch tap, fill toggle, text content), on selection change, before every new action, and at the start of `undo`/`redo` — so un-committed edits are never lost. Continuous controls should call the public `commitPendingChanges()` from `onValueChangeFinished`. History does not track background bitmap or style defaults.

### `:photoeditor-core` layout (`src/main/java/io/github/photoforge/`)

- `domain/` — `EditElement.kt` (sealed elements + `EditorShape` + `EditorState` + `EditorTool`), `ShapeToolState.kt`, `EditorColors.kt`. Pure data.
- `canvas/` — `PhotoEditorCanvas.kt` (public surface), `EditorCanvas.kt`, `DraggableElement.kt`, `TextElementContent.kt` (uses `BasicText`, NOT material3), `ShapeElementContent.kt` (internal), `EditorShapePaths.kt` (public path builder).
- `image/BitmapDecoding.kt` — public `decodeEditableBitmap`: ≤4096px downsampling, software allocation. Hardware bitmaps do **not** break export (`Bitmap.copy` converts them; verified by `src/androidTest/.../HardwareBitmapExportTest`), and `loadImage` copies them to software anyway.
- `export/` — `ImageExporter.kt`, `DrawingPathBuilder.kt` (bezier smoothing shared by preview + export), `SaveDestination.kt` (public sealed: `Gallery(subFolder)` / `File(file)`).
- `geometry/ImageGeometry.kt` — Fit image rect, screen↔ratio mapping and on-screen size unit (internal, unit-tested).
- `history/HistoryManager.kt` — undo/redo deque (internal).
- `state/` — `PhotoEditorState.kt` (public holder + `rememberPhotoEditorState()`), `PhotoEditorStateSaver.kt` (internal).
- Tests live here: `src/test/.../{geometry,history,state}/`.

### `:photoeditor-ui-default` layout (`src/main/java/io/github/photoforge/ui/`)

- `PhotoEditor.kt` — public entry: theme + host; optional `colors`/`typography` token overrides, `onClose` (null hides the close button), `emojis`, `swatchColors`.
- `PhotoEditorScreen.kt` — the layout (a plain `Column`, no Material `Scaffold`), panel orchestration, empty state; takes `canvasContent` slot. `internal`. **The bars take layout space rather than overlaying the canvas**: top bar → `weight(1f)` canvas band → bottom toolbar, so the band is exactly the reachable editing area and nothing can be drawn or parked behind the chrome. Keep that inset constant anyway: elements are stored in bitmap space so nothing would drift, but a band that resized when a sheet opened would rescale the photo under the user's finger. The chrome fades via `graphicsLayer { alpha }` while `isInteracting`, never via `AnimatedVisibility`, for the same reason. Tool sheets (`ToolSheets`) float over the bottom of the band with no dismiss scrim — the canvas stays live underneath, and they close via their own header, Shape's Done, picking an emoji, or switching tabs.
- `EditorHost.kt` — `EditorHostContent` adapter (internal): state holder → screen params + canvas slot.
- `shapetool/ShapeToolPanel.kt` — **public** stateless Shape panel (header, 4-column shape grid, color swatches, stroke slider + live px pill, fill toggle) + `@Preview`s (light/dark/selection states). Binds to core's `ShapeToolState` via callbacks only.
- `emojitool/EmojiToolPanel.kt` — **public** stateless Emoji panel: grid of tappable strings, `emojis: List<String> = PhotoEditorDefaults.emojis` (any string works — text-sticker shortcut; core is list-agnostic).
- `components/` — `EditorTopBar.kt` (**public** stateless top bar: accent confirm circle at start; add-image/undo/redo/close utility cluster at end; takes core's `EditorHistoryState`; null `onAddImage`/`onClose` hide the buttons), `EditorToolbar.kt` (bottom nav tabs), `EditorStylePanel.kt` (Text/Emoji/Draw/selected-element styling + delete-selected), `ColorSwatches.kt` (`ColorSwatchRow` — THE shared selection language for colors: 34dp swatch, double ring + checkmark, luminance-computed checkmark contrast), `TextInputDialog.kt`. Internal except `EditorTopBar`.
- `icons/EditorIcons.kt` — internal hand-built `ImageVector`s (Undo/Redo `autoMirror`, AddPhoto, ImagePlaceholder) so the lib avoids the material-icons-extended dependency; keep it that way.
- `theme/` — `PhotoEditorTheme.kt` (public tokens: `PhotoEditorColors` (9 slots), `PhotoEditorShapes`, the CompositionLocals, `lightPhotoEditorColors()`/`darkPhotoEditorColors()`, `PhotoEditorTheme(colors, typography, shapes)`; derives an internal Material colorScheme so M3 dialogs/sliders match), `PhotoEditorTypography.kt` (8 text-style tokens, no fontFamily/no color — color comes from `PhotoEditorColors` at call sites), `PhotoEditorDefaults.kt` (`emojis` (Unicode ≤ 13), `swatchColors` = re-export of core's `EditorColors.Palette`, `lightColors()`/`darkColors()`, opt-in `colorsFromMaterialTheme()` bridge — the lib never reads `MaterialTheme` implicitly). **Zero hardcoded colors or sp sizes in components** — everything reads the locals (`grep -rnE "\.sp\b" photoeditor-ui-default/src` must only hit `theme/`); keep it that way.

Accessibility: canvas elements are one labelled `Role.Button` each (`accessibilityLabel()` in `DraggableElement.kt`: "Text: …", "Emoji …", "<Kind> shape") with `selected` state and an accessibility click that selects; each freehand drawing is announce-only, labelled by `drawingAccessibilityLabel()` in `DrawingAccessibility.kt` ("Yellow drawing, top right, 1 of 6": hue-based colour word, one of nine areas, position among drawings in paint order) on a stroke-sized `DrawingAccessibilityArea`, **never on the full-size paint layer** (Android drops nodes a later sibling fully covers, so a full-size label hides everything beneath it from TalkBack); the photo is "Photo being edited". Icon-only controls need a `contentDescription`; icons next to a text label get `null` so it isn't read twice; touch targets ≥48dp (`minimumInteractiveComponentSize`). The baseline-profile generator relies on these labels. Covered by core `canvas/PhotoEditorCanvasSemanticsTest` and `canvas/DrawingAccessibilityTest`; what TalkBack can actually *reach* (after that pruning, which Robolectric doesn't model) is checked on a device by `src/androidTest/.../canvas/DrawingTalkBackTest`.

Design rule: every selectable element (shape chips, swatches, nav tabs) uses one selection language — `accentContainer` bg + `accent` border/tint when selected, `surfaceVariant` + `onSurfaceVariant` when not, with a non-color cue (border width, checkmark, label weight).

### Permissions

**Neither library module declares any permission** — keep it that way so consumers never inherit one. MediaStore writes (and the demo's `PickVisualMedia` picker) need no permission on API 29+. `SaveDestination.Gallery` legacy writes on API 24–28 need `WRITE_EXTERNAL_STORAGE` — declaring it (with `maxSdkVersion=28`) and requesting it at runtime is the consumer's job; the demo app's manifest shows the entry. `SaveDestination.File` (app-private paths) needs no permission.
