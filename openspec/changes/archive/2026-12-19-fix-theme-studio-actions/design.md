# Design

## Context

Baseline: `main` at `d3fb2ead`. Paths are relative to `app/src/main/kotlin/app/pi/ui/`.

- `settings/PiThemeStudioSheet.kt` puts the title, description and preview card in a `PiSheet`, then a settings area with `heightIn(max = 390.dp).verticalScroll(...)`, then a divider and `PiSheetActionBar` (Cancel, Save). `PiSheet` sizes to its content up to the space below the status bar. Nothing in the column is flexible, so on a short display the measured content exceeds the sheet and the last children (divider, actions) get no height: the reported Fold8 symptom.
- `settings/AppearanceScreen.kt` passes `onSaved` / `onSavedPair`. With Auto-Switch (`followSystem`) on, a saved theme fills the slot matching its brightness (`"$light/$dark"`); off, it becomes the theme. The sheet does not know which, so its button always says Save & Apply.
- Themes are saved to the phone's agent folder and the app resolves its palette from the phone's settings and files (`PiSessionSettingsSync.refreshThemeImpl`), so applying works in Studio mode. But `onSettingWrittenImpl` also calls `syncEngineSetting("theme")`, which sends `setTheme` to the attached engine: in Studio mode, the Mac.

## Goals / Non-Goals

**Goals:** reachable actions everywhere; a save label that states its effect; no phone theme written to the Mac.

**Non-goals:** redesigning the gallery or editor, syncing themes between phone and Mac, changing theme JSON or storage.

## Decisions

### D1. The settings area takes the remaining space

Replace `heightIn(max = 390.dp)` with `weight(1f, fill = false)` on the scrolling settings column. The sheet's content column is measured with the sheet's bounded height, so the weighted child gets what is left after the header, preview and actions, and scrolls within it; on tall screens it still wraps its content. `PiSheet` already pads for navigation and the keyboard (`navigationBars ∪ ime`); the sheet's own `imePadding()` is consumed there and adds nothing.

### D2. The sheet is told the slot

Add `autoSwitch: Boolean` to `PiThemeStudioSheet`, from `followSystem`. Label: pair → "Save Pair & Apply"; else auto-switch → "Save as Night theme" when the previewed polarity is dark, "Save as Day theme" when light; else "Save & Apply". Strings via `tr()`.

### D3. Skip the engine theme sync on the Mac

In `onSettingWrittenImpl`, do not call `syncEngineSetting` for `theme` when the attached engine is a `RemoteTailscaleTransport`. The palette refresh (`refreshTheme`) still runs. Local engines keep the sync.

## Risks / Trade-offs

- A Mac theme previously overwritten by the phone stays as it is → the owner can reset it on the Mac; the app no longer changes it.
- A very short window could leave little room for the settings area → it still scrolls; the preview card keeps its size so the owner sees the result.

## Implementation Notes (2026-12-18)

Implemented as D1 to D3 in build 49. The owner confirmed on the Fold8 that both actions are visible and saving works. The save label and the Studio-mode sync decision are unit-tested (`ThemeStudioActionsTest`).

## Migration Plan

None.
