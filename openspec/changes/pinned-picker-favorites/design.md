## Context

`PinnedSessionsStore` (`openspec/changes/sessions-drawer-pinned-section`) established a clean, zero-ceremony pattern for device-local pinned favorites: a `SharedPreferences`-backed singleton holding an ordered newline-delimited list in Compose `mutableStateOf`, with pure unit-testable ordering/encoding/resolution helpers and a `Pinned` section at the top of the list hidden when empty or while searching.

## Goals / Non-Goals

**Goals:**
- One-tap pin/unpin on every model row and project folder row without closing the picker.
- Consistent `Pinned` section at the top of model pickers and project folder pickers when at least one listed item is pinned and no search filter is active.
- Keep pinned items visible in their original provider/folder section below (so users looking alphabetically or by provider still find them, with their pinned state indicated).
- Surface pinned folders first in `StudioWelcomeFolder` quick-switch chips.
- Fix `GenComparisonBlock`'s broken horizontal footer so `note` always renders at full card width and `Recommended` + citations wrap cleanly.

**Non-Goals:**
- No daemon-side sync or new daemon endpoints; pins are stored locally on device via `SharedPreferences`.
- No drag-to-reorder for pinned models or folders in this change (most recently pinned appears first).

## Decisions

### D1. Model pin store (`PinnedModelsStore`)
- `SharedPreferences("pi_pinned_models.v1")`, key `"pinned_keys"`, newline-delimited ordered list, capped at 24.
- Canonical key format: `modelPinKey(provider, id)` -> `"${provider.orEmpty().trim()}/${id.trim()}"` (trimmed, preserving exact provider/id case to match `PiResponses.ModelInfo` and `ModelFacts`).
- Pure helpers: `modelPinKey`, `togglePinnedModelKey`, `encodePinnedModelKeys`, `decodePinnedModelKeys`, `resolvePinnedModels`.
- Both `ChatSheets.kt` (`ModelPickerSheet`) and `ModelsSheets.kt` (`ModelPickerSheet`) read/write the same `PinnedModelsStore`.

### D2. Folder pin store (`PinnedFoldersStore`)
- `SharedPreferences("pi_pinned_folders.v1")`, key `"pinned_keys"`, newline-delimited ordered list, capped at 24.
- Studio folders use `workspace.id` directly (`"repo:..."`, `"worktree:..."`, `"knowledge"`).
- On-device projects use `localFolderPinKey(entry.name)` -> `"local:${entry.name}"` so they live cleanly alongside Studio IDs without collision.
- Pure helpers: `localFolderPinKey`, `togglePinnedFolderKey`, `encodePinnedFolderKeys`, `decodePinnedFolderKeys`, `resolvePinnedFolders`, `welcomeQuickFolders`.
- `welcomeQuickFolders(current, pinned, recents, limit = 4)`: puts pinned Studio workspaces first (excluding `current`), then `SCRATCH_WORKSPACE` and recent code workspaces, deduplicated and capped at 4.

### D3. Picker UI ergonomics
- Trailing pin button on each row uses a compact interactive touch target (`32.dp`) with `PiIcons.Pin`, tinted `palette.accent` on subtle accent tint when pinned, and `palette.muted` / `palette.dim` when unpinned, with `PiHaptic.Tick` feedback.
- Distinct `LazyColumn` keys (`"pinned:$key"` vs provider keys) prevent duplicate-key crashes when a pinned model also appears in its provider group.
- Pinned section header displays `PiIcons.Pin` + `tr("已置顶", "Pinned")` + count badge, and hides completely when 0 pinned items match or while a search query is active.

### D4. Comparison footer layout (`GenComparison.kt`, `GenBlockChrome.kt`, `GenBrief.kt`)
- `GenBlockCard`'s footer slot is a `RowScope`. Placing a `Column(Modifier.fillMaxWidth())` inside `GenComparisonBlock`'s footer preserves `GenBlockCard`'s API for all other callers while giving the comparison footer full vertical layout control.
- Inside `GenComparisonBlock`'s footer `Column(verticalArrangement = Arrangement.spacedBy(PiSpacing.small))`:
  1. If `pickName != null || block.sources.isNotEmpty()`: a `FlowRow` with `Arrangement.spacedBy(PiSpacing.inline)`, `verticalArrangement = Arrangement.spacedBy(PiSpacing.tiny)`, and `itemVerticalAlignment = Alignment.CenterVertically` containing `GenTag("Recommended · ...")` and `GenCitations(block.sources)`.
  2. If `note != null`: `GenFooterText(note, Modifier.fillMaxWidth())` so the note always spans the full card width.
- `GenCitations` switches from `Row` to `FlowRow` so 5+ citation badges wrap cleanly instead of clipping or crowding siblings.
- `GenBriefBlock`'s footer passes `Modifier.weight(1f, fill = false)` to `GenCitations` so long citation rows wrap beside the primary action button rather than pushing it off-screen.
