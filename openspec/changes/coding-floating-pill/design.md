# Design

Spec: board `coding-floating-pill`, revision 6, direction `a` (see `parity.json`).

## Decisions
1. **Form of the pill.** Project and Status stand side by side if the switch, "Project" and the longest status with a count fit. Else Filter. Decided by width and type only, so that no choice changes the form. A long project is cut short. What does not fit even then scrolls inside the pill.
2. **One project.** `SessionGroupCollapse.project` stays the one place. Sessions knows a project by its folder, Changes by its name; the workspace `repo:<name>` joins the two. The menu lists the projects with sessions first, then those that only have changes. While a search or "Named only" leaves fewer sessions, the list of projects stays as it was.
3. **No fade over Changes.** Its stages scroll inside themselves and nothing passes behind the pill. `PiFloatingPage(edge = false)`.
4. **No back arrow while Changes is searched**, as drawn: it would take width and change the form. The search button and Back close it.
5. **Not drawn on the board:** the switch of Sessions and Tree without a Mac uses the same pill, with Tree's buttons beside it. A drawer over a chat keeps its back arrow.

## Component inventory
| Element | Built from |
|---|---|
| Pill, segments | `PiPlacePill.kt`: `piFloatingCapsule`, `Segment`, `Picker` |
| Drop-downs | `PiMenu`; Filter: `PiMenuPanel`, `PiSeg`, `PiMenuRow` |
| Count | `PiCount`, new, in `PiPlacePill.kt` |
| Search | `RoundButton`, `SessionSearchField` |
