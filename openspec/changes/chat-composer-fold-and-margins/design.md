## Context

Baseline: `main` at `3e21bb35`.

1. **Compose bubble (`ChatComposer.kt` + `ChatScreen.kt`)**:
   - `Composer` is rendered inside a floating bottom dock layered over the chat `LazyColumn`. Its measured height (`dockHeightPx`) dynamically feeds `listBottomPad = dockHeightDp + 12.dp` so the last transcript row always clears the dock.
   - The expanded composer has up to four stacked regions: optional Bash banner, top model/thinking/idea/context strip, 1–7 line `BasicTextField`, and bottom action row (`/` `@` `!` `Attach` `History` `Sources` + Send/Steer/FollowUp/Stop).
   - `ChatScreen.kt` already has a strict anti-ANR rule on `LazyListState` (do not subscribe to `firstVisibleItemScrollOffset` outside real scroll drags; do not introduce `BoxWithConstraints` or `SubcomposeLayout` inside `LazyColumn` rows).

2. **Chat margins & Appearance (`ChatScreen.kt`, `AppearanceScreen.kt`, `PiSettingsRegistry.kt`, `PiSessionSettingsSync.kt`)**:
   - `ChatScreen.kt:1584-1589` currently applies `PaddingValues(start = PiSpacing.pageHorizontal, end = PiSpacing.pageHorizontal)` (`14.dp`) on the entire `LazyColumn`, so every block — user bubbles, assistant prose, and tool cards — shares one fixed 14 dp edge.
   - `AppearanceScreen.kt` already owns `app.appearance.proseFont`, `codeFont`, `codeLigatures`, `fontSize`, `typography` (Reading Density), `uiScale`, and live preview cards (`LiveAppearancePreviewCard` and `StickyAppearancePreviewBar`). All `app.appearance.*` settings flow live through `PiSessionSettingsSync.kt` → `SessionModels.kt` (`ChatPrefs`).

## Goals / Non-Goals

**Goals:**
- Fold the floating compose bubble to a single calm row (`~48–52 dp`) when the user scrolls the transcript, and re-expand it cleanly on tap without disturbing `TailFollow` or losing draft state.
- Add a 1-tap inline chat text margin control in Appearance (`app.appearance.chatTextMargin`) that tunes horizontal margins on assistant prose (`AssistantText`) while keeping user message bubbles, the compose bubble, and tool/activity cards at their standard margins.
- Keep all strings strictly bilingual (`tr("中文", "English")`) and preserve all cold-start and zero-jank scrolling invariants.

**Non-Goals:**
- Changing the user message bubble width/shape or the floating composer's outer margin (`PiSpacing.composerPageMargin`).
- Auto-expanding the composer solely by scrolling back down (re-expansion is triggered by tapping the folded bar or an explicit compose action).
- Persisting folded/expanded state across app restarts.

## Decisions

### D1. User-input scroll detection via `NestedScrollConnection`
Attach a lightweight `NestedScrollConnection` to the chat transcript container (`Modifier.nestedScroll(...)`) instead of reading `LazyListState` offsets in a `snapshotFlow`:
- Inspect `onPreScroll(available, source)` only when `source == NestedScrollSource.UserInput`.
- Accumulate vertical drag distance (`|available.y|`) while `!composerFolded && !imeVisible && !paletteOpen && !emptyTranscript`. Once accumulated user scroll exceeds a small threshold (`24.dp`), set `composerFolded = true` and reset the accumulator. Reset the accumulator on `onPostFling` / `source != UserInput`.
- Programmatic `TailFollow` scrolling and `viewportTopCompensator` never dispatch `NestedScrollSource.UserInput`, so streaming replies never fold the composer unexpectedly and there is zero `snapshotFlow` / ANR risk.

*Alternative considered:* Observing `listState.isScrollInProgress` + `firstVisibleItemScrollOffset` in `LaunchedEffect`. Rejected because `ChatScreen.kt` explicitly guards against reading `firstVisibleItemScrollOffset` outside drag loops and `isScrollInProgress` can fire on tiny accidental micro-drags.

### D2. Single-row folded composer presentation and tap behavior
Add `folded: Boolean` and `onExpand: () -> Unit` parameters to `Composer` in `ChatComposer.kt`:
- When `folded` is `false`: render the existing multi-row ceramic capsule unchanged.
- When `folded` is `true`: render a single-row capsule (`minHeight = 48.dp`, same `piFloatingCapsuleShadow` + `piCeramicSurface` + theme border) with:
  - Leading/main tappable area (`weight(1f)`): single-line `Text` showing the ellipsized draft preview if `draft.isNotBlank()`, or the standard placeholder (`"Ask, explore, sketch…"` / `"Message pi…"`), plus a compact attachment count badge when attachments are staged.
  - Trailing side: when `streaming`, keep the compact red Stop button tappable directly without forcing expansion; when idle, show a subtle expand/compose icon (`PiIcons.ChevronUp` or `PiIcons.Edit`).
- Transition between folded and expanded using `AnimatedContent` (or `AnimatedVisibility` on the top control strip + bottom tool row + compact single-row padding) with `PiMotion.quick()` / `PiMotion.snappy()` so height animates smoothly without jitter.
- Tapping the folded bar sets `composerFolded = false` (re-expands the full composer without yanking open the soft keyboard automatically, so the user can either tap model/thinking/Idea/attachments or tap into the text field to type).
- `composerFolded` resets to `false` on `emptyTranscript`, session switch, `imeVisible == true`, Quote, Edit & fork, starter-chip tap, or pending draft arrival.
- While folded, `dockHeightPx` naturally reports the smaller height to `listBottomPad`, immediately freeing vertical space at the bottom of the transcript.

### D3. Per-row horizontal margins for `app.appearance.chatTextMargin`
Store the setting as a string stop under `app.appearance.chatTextMargin` (matching `app.appearance.fontSize`):
- Stops (dp): `8` (*Narrow* / 窄), `14` (*Default* / 默认, matching current `PiSpacing.pageHorizontal`), `20` (*Medium* / 适中), `26` (*Wide* / 宽), `32` (*Book* / 舒展).
- Helper `ChatTextMargins` (pure Kotlin, unit-tested) parses/normalizes the stored value with fallback `14`, and exposes `textMarginDp: Dp`.
- Surface in `PiSettingsRegistry.kt` (under `G_APPEARANCE`), `PiSessionSettingsSync.kt` → `ChatPrefs.chatTextMarginDp`, and `AppearanceScreen.kt` as an `InlineSegmentRow` right below **Reading Density** (plus reflected in `LiveAppearancePreviewCard` where the user bubble stays full-width and the assistant text insets dynamically).
- In `ChatScreen.kt`:
  - Change the transcript `LazyColumn`'s `contentPadding` horizontal edges from `PiSpacing.pageHorizontal` to `0.dp`, and apply horizontal padding per row:
    - `ChatRow.Single` with `item is AssistantText` → `Modifier.padding(horizontal = prefs.chatTextMarginDp)`
    - All other `ChatRow.Single` (`UserMessage`, `ToolCall`, `ThinkingBlock`, `Notice`, `ErrorText`, `CompactionMarker`, `BranchSummary`, `DateSeparator`, `HookMessage`, `SkillInvocation`) and `ChatRow.ActivityGroup` → `Modifier.padding(horizontal = PiSpacing.pageHorizontal)` (`14.dp`).
  - Provide `LocalChatTextMarginDp` (default `PiSpacing.pageHorizontal`) so width-deriving rich blocks inside `AssistantText` (such as `PiMermaidView` using `LocalConfiguration.current.screenWidthDp`) subtract `2 * LocalChatTextMarginDp.current` instead of a hardcoded `28.dp`, preventing horizontal clipping at wider margins without using `BoxWithConstraints`.

*Alternative considered:* Keeping `14.dp` on `LazyColumn` and only adding extra padding (`0 / +6 / +12 / +18 dp`) inside `AssistantTextBlock`. Rejected because moving horizontal padding to the row level is equally simple, keeps every bubble/card at exact `14.dp`, and also allows a tighter `8.dp` stop for owners who want narrower margins on compact screens.

## Risks / Trade-offs

- [Dock height shrinking during fold while `atBottom` is true] → When scrolled up, shrinking `listBottomPad` is invisible; when near the bottom, `TailFollow` already reads `afterContentPadding` each snapshot so no scroll jump occurs. Verify on the Galaxy A35 test phone.
- [Rich blocks inside `AssistantText` under wide 32 dp margins] → Code blocks, tables, and Mermaid diagrams inherit the reduced width via `fillMaxWidth()` and `LocalChatTextMarginDp`; audit `PiMermaidView` and `PiMarkdownComponents` for any hardcoded `pageHorizontal` width assumptions.
- [Row-level horizontal padding must not break search highlight borders] → Apply the row's horizontal padding *before* `highlightModifier` so search highlight boxes align neatly with each row's content width.

## Migration Plan

No data migration. Existing users without `app.appearance.chatTextMargin` default to `14 dp` (pixel-identical to today), and composer folding activates immediately with zero configuration needed.

## Open Questions

- Should tapping the folded compose bubble only re-expand the bubble (letting you choose between typing, switching model/Idea, or tapping tools), or should it also immediately open the soft keyboard? (Default in D2: expand only; easy to switch to expand + focus if preferred.)
- Are the 5 text margin stops (`8 / 14 / 20 / 26 / 32 dp`, default `14 dp`) the right range, or would you prefer a finer slider or different range?
