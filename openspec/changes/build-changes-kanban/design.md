# Design

## Context
Approved changes-kanban r11, direction a, all screens in parity.json. Extend SessionsScreen, replace the Changes timeline, not the app frame. Use the board files under revisions/11, including a/kanban.css, a/board.js and a/sessions.js.

## Goals / Non-Goals
One trustworthy stage per item. Use real linked records and existing answer and build routes. No dragging, simulated results, inferred approvals, automatic deployment, or duplicated chat state.

## Component inventory
|Element|Existing part|
|---|---|
|Header, filters, scroll fades|PiFloatingPage, PiSpacing, PiFilterRow, PiChip, PiTabBar and PiEdgeScrim|
|Columns and fold controls|New shared column using PiMotion, PiIcons, piClickable and PiType; PiPaneHandle is a two-pane drag handle, not a labeled rotating stage|
|Cards and buttons|PiCardGroupPosition.Single, slimGroupColors, PiIcons, PiType, PiTick and PiPrimaryButton; add shared lane, card and record link styles to ui/components for the board sizes|
|Review and detail|SignOffHere, SignOffItems, PiVerdictToggle, PiTextField, PiSheet, DetailLink|
|Sessions|SessionsPart, DrawerSessionRow, AttentionPill, StartBar and ProjectFilters|

## Decisions
Keep the legacy wire stages and the server's release journal, and add a board projection with checked-revision evidence and compact counts. Target evidence follows revision ancestry, not version strings. Existing sign-off authority rechecks delivery at submission. Handle legacy servers without guessing. Preserve the source chat's answer drafts. Fold on wide displays only (40 dp visible, 48 dp target); snap narrow columns with a 46 dp peek and 12 dp gutters. Keep filters and per-lane list states independent. Ordinary sessions use stable session keys and the drawer's activity times, not coding event order.

## Risks / Trade-offs
Older deployments may lack test evidence; do not claim unverified success. A missing checklist is not acceptance. Keep closed history paged. Validate Bilingual labels, dense and longer content, real gestures, and screenshots with owner-approved examples only in tests. A35 only.

## Verification against revision 11

The A35 ran the actual Compose screen with loopback records from the signed examples, at 445 × 1038, 360 × 800 and 870 × 657 dp. Compare was run on all 14 screens, with both light and dark Solarized, system type and native text size. The interaction checks exercise a real swipe and the final column position, all linked sheets, a partial review, a problem note, fold/reopen and Working now/Recent. The first swipe test only checked composition, which also matched an offscreen neighbor. The final test checks the landing position instead.

Revision 11's 5 dp row inset, full line height, 2 dp advice gap and 3 dp button margins are scoped to inline reviews. With 48 dp controls, the compact rows measure 58 dp and the gap to Submit is 9 dp. On A35, the rendered review block measures 259 vs 257.6 dp (cover), 309 vs 305.8 dp (wide), and 439 vs 419.4 dp (narrow with problem note). On narrow, all three measured questions and Submit are within 1.5 dp of the mock's vertical placement; the block continues below the fold. The native test also checks the third item. The same OwnersTheme (Solarized, system face) is used for the comparison with design/goldens/coding/{sessions,changes}.light.1.webp and design/goldens/unfolded/changes.light.1.webp. The shared page insets, controls and existing chat pane are preserved.

The measured comparison is **not** an exact match. The owner was shown all 14 pairs on 2026-12-31, reported the off-center "All" filter (fixed in PiChip, 17 and 17.5 dp at its sides), and then said: "No more tests, just land this work on main." He did not agree to single differences, so parity.json lists none. Native top insets were 41.5, 33.5 and 81.5 dp vs the mock's 36 dp; on the wide A35 test configuration the expanded card requires scrolling to reach Submit. The native palette, icons, borders, shadows, text wrapping, sheet spacing, active chat highlight, chat toolbar, composer and scroll positions differ. Some shared controls and offscreen rows lack matching measurement IDs. Evidence only: design/boards/changes-kanban-check, 14 pairs cropped from the comparison tool's output (approved on left, A35 on right); this is not a new design revision. That board stays in the owner's main checkout and is not committed.
