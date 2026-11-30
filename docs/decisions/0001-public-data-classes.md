# 0001 — Public `data class` types stay through 0.x, guarded by the API check

- **Status:** Proposed (needs the maintainer's sign-off before 1.0.0)
- **Date:** 2026-11-30
- **Context:** roadmap item #16, API lock-down (PR 7)

## Context

17 public types are Kotlin `data class`es:

- **Core:** `EditElement.Text` / `Emoji` / `Drawing` / `Shape`, `EditorState`,
  `ShapeToolState`, `EditorHistoryState`, `ExportFormat.Jpeg` / `Webp`,
  `SaveDestination.Gallery` / `File`, `EditorError.ExportFailed`.
- **UI:** `PhotoEditorColors`, `PhotoEditorShapes`, `PhotoEditorTypography`.

A data class's generated members are part of its binary API: the
constructor, `copy(...)` and `componentN()`. Adding a property changes
their signatures, so an app compiled against version N can crash with
`NoSuchMethodError` against version N+1 unless it is recompiled. Today that
is 108 `copy`/`componentN` lines in `api/*.api` (72 without the
`copy$default` bridges).

For a library that wants to add fields over time (fonts, opacity, filters,
crop), that is a real cost after 1.0.

## Options

1. **Keep data classes; make every break visible.** `apiCheck` fails on any
   change to the generated members, so a new field can't slip out
   unnoticed. It's then either a minor-version bump (pre-1.0) or a
   deliberate decision.
2. **Plain classes with hand-written `copy`.** Write `equals`/`hashCode`/
   `toString` and a `copy` that can grow, using `@JvmOverloads` or a
   builder. Binary-compatible additions, but a lot of boilerplate, easy to
   get subtly wrong (forgetting a field in `equals`), and it breaks every
   existing `copy(...)` and destructuring call now.
3. **Interfaces + internal implementations + builder functions** (the
   Compose-style approach). This is the most evolvable, but also the
   largest rewrite, and it makes the element model harder to read and test.

## Decision

**Option 1 for 0.x.** Pre-1.0 the minor version is already allowed to break
(see the README), and the model is still moving. Locking it into
hand-written classes now would freeze shapes that are likely to change.
`explicitApi()` plus the `apiCheck` baseline turn "accidental break" into a
reviewed diff to `api/*.api`, which is the protection that matters before
1.0.

**Revisit before 1.0.0.** Types that users construct themselves and that
are expected to grow (`EditElement.*`, `EditorState`, the theme token
classes) are the candidates for option 2 or 3. Small, closed value types
(`EditorHistoryState`, `ExportFormat.*`, `SaveDestination.*`,
`EditorError.*`) are fine as data classes long-term.

## Consequences

- Adding a field to any type listed above changes `api/*.api`. The PR has to
  include the `./gradlew apiDump` diff and a CHANGELOG entry, and it
  can only ship in a minor (0.x) release.
- Consumers on 0.x should recompile when upgrading minor versions. The
  README already says to pin exact versions.
