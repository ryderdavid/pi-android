# Design

## Context
Design board changes-kanban is a proposal, not a new app mode. Compare against design/goldens/coding/changes and unfolded/changes; use the current AppTabs ordering with Research.

## Goals / Non-Goals
A change stays identifiable through each stage. Expand only what needs attention. Do not invent manual changes of state, allow approval before installation, or run any action outside this preview.

## Component inventory
|Element|Existing basis|
|---|---|
|App frame and filters|PiFloatingPage, PiEdgeScrim, PiTabBar / PiTabRail, PiSeg, PiChip, PiFilterRow and PiSpacing|
|Column and count|PiType.rowTitle and caption, PiLineStop count without the vertical line; layout only|
|Change card and links|PiCardGroupRow.Single with slimGroupColors, PiIcons, PiTextAction and PiChip|
|Check or problem|SignOffHere, SignOffItems, PiVerdictToggle, PiTextField, PiPrimaryButton|
|Related records and project filter|PiSheet, PiTextAction, PiType, PiMotion|

## Decisions
Use horizontally snapping stages and independent vertical lists. Reveal part of the neighbouring column on the cover. Give the open Fold the space now used by its idle detail pane. Preserve filters and use the title for change details, leaving only three small linked controls. A confirmed delivery can expose its checklist. Selecting a mark never submits. A sample reply models checks, follow-up, and eventual closure, not a move by drag.

## Risks / Trade-offs
More swiping on a phone is offset by Needs you and direct links. Use long branches, large type and a failed submission to check small screens and recovery. All data is illustrative and resets on reload.
