## Why

Users frequently switch between a small working set of favorite models (across multiple providers) and a handful of active project folders (in Mac Studio and on-device workspaces). Scrolling or searching through long provider lists or repository lists on every switch adds friction — the same friction that `PinnedSessionsStore` solved for the Sessions drawer.

Separately, the generative UI `comparison` card footer currently packs the `Recommended · <option>` badge, the `note` text, and the source citation chips into a single horizontal `Row`. On phone screens, this squeezes the `note` text into a ~40dp vertical sliver that wraps mid-word across a dozen lines.

## What Changes

- **Persistent pinned models store (`PinnedModelsStore`)**: SharedPreferences-backed ordered store (most recently pinned first, capped at 24) with pure helpers for JVM unit tests, keyed by `"<provider>/<id>"`.
- **Model pickers**:
  - `ChatSheets.kt` (`ModelPickerSheet`): render a `Pinned` section at the top of the list when not searching and at least one listed model is pinned, plus a one-tap trailing pin toggle button on every `ModelRow`.
  - `ModelsSheets.kt` (`ModelPickerSheet`) & `ModelsKit.kt` (`ModelRow`): share `PinnedModelsStore`, render the same `Pinned` section at the top when not searching, and show the trailing pin toggle button.
- **Persistent pinned folders store (`PinnedFoldersStore`)**: SharedPreferences-backed ordered store (most recently pinned first, capped at 24) with pure helpers for JVM unit tests, storing Mac Studio workspace IDs (`repo:...`, `worktree:...`, `knowledge`) and namespaced on-device project keys (`local:<name>`).
- **Project folder pickers**:
  - `StudioTarget.kt` (`StudioTargetDialog`): render a `Pinned` section above `All folders` when not searching and at least one listed folder is pinned, with a one-tap trailing pin toggle button on every row (toggling pin does not select or close the dialog).
  - `StudioMode.kt` (`StudioWelcomeFolder`): prioritize pinned folders ahead of recent folders in the quick-switch chips under the empty-chat greeting.
  - `StudioMove.kt` (`StudioMoveSheet`) & `StudioHandoffSheet.kt` (`RepositoryPicker`): share `PinnedFoldersStore` to show pinned projects at the top with pin toggles.
  - `ProjectSheets.kt` (`WorkspaceRootSheet`): show a `Pinned` section between `Current` and `Other Projects` when not searching, with a one-tap trailing pin button on each project row.
- **Generative UI comparison footer fix**:
  - `GenComparison.kt`: replace the single-line `Row` footer with a vertical `Column` holding a wrapping `FlowRow` for the `Recommended` tag + citations above a full-width `GenFooterText` note.
  - `GenBlockChrome.kt` & `GenBrief.kt`: make `GenCitations` use `FlowRow` so long citation lists wrap cleanly, and let `GenBrief` constrain citations without pushing its action button off-screen.

## Capabilities

### New Capabilities
- `picker-pinned-favorites`: Persistent pinned favorites sections and one-tap pin toggles across model pickers and project folder pickers.

### Modified Capabilities
- `generative-ui`: Comparison card footer stacks recommendation/citations above full-width note text and wraps citations cleanly on phone widths.

## Impact

- **App**:
  - `app/src/main/kotlin/app/pi/ui/models/PinnedModelsStore.kt` (new)
  - `app/src/main/kotlin/app/pi/studio/PinnedFoldersStore.kt` (new)
  - `app/src/main/kotlin/app/pi/ui/chat/ChatSheets.kt`
  - `app/src/main/kotlin/app/pi/ui/models/ModelsSheets.kt`
  - `app/src/main/kotlin/app/pi/ui/models/ModelsKit.kt`
  - `app/src/main/kotlin/app/pi/studio/StudioTarget.kt`
  - `app/src/main/kotlin/app/pi/studio/StudioMode.kt`
  - `app/src/main/kotlin/app/pi/studio/chat/StudioMove.kt`
  - `app/src/main/kotlin/app/pi/studio/chat/StudioHandoffSheet.kt`
  - `app/src/main/kotlin/app/pi/ui/screens/ProjectSheets.kt`
  - `app/src/main/kotlin/app/pi/ui/genui/GenComparison.kt`
  - `app/src/main/kotlin/app/pi/ui/genui/GenBlockChrome.kt`
  - `app/src/main/kotlin/app/pi/ui/genui/GenBrief.kt`
- **Tests**:
  - `app/src/test/kotlin/app/pi/ui/models/PinnedModelsStoreTest.kt` (new)
  - `app/src/test/kotlin/app/pi/studio/PinnedFoldersStoreTest.kt` (new)
