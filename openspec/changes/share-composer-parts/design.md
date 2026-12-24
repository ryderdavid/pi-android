## Decisions

- D1 Extract, do not copy: the main composer's own code moves to `ui/components/PiComposerParts.kt` and the main composer calls it. A copy would drift again
- D2 The main composer must look the same before and after, compared pixel by pixel
- D3 The guard is a ratchet. `tools/ui-consistency-baseline.json` holds the count per file and rule. More than that fails; fewer asks to lower the number with `--update`, which refuses to raise one. A new file starts at zero
- D4 A deliberate exception is written where it is made: `// ui-check: allow <rule>: <reason>` on the line or the one above. The reason is required
- D5 `ui/components` and `ui/theme` are where shared parts are made, so they are exempt
- D6 The rule is also in `openspec/config.yaml`, so every new design is asked for it before any code exists, and in AGENTS.md
- D7 The daemon sends the note Rakazo stores with a step instead of the step's label. An app with an older daemon shows no steps
- D8 The shared text style uses `LineHeightStyle.Mode.Minimum` instead of `PerLine`. Compared on replies, lists, headings, quotes, code, tables, formulas, Chinese, emoji, stacked accents and every text role, in Plex and the system typeface: blocks get 0 to 11 dp shorter in total and nothing is cut off. `Fixed` crowds tall lines

## Component inventory

| Element | Existing part |
|---|---|
| Message box | `PiComposerShell`, `composerTextStyleOf`, `PiComposerSendButton`, `PiComposerStopButton` (extracted here) |
| Sessions, close and Rakazo buttons, name plate | `piFloatingCapsule` |
| Fade under the header | `PiEdgeScrim` |
| Bubbles | `piSurface` with `PiShapes.bubbleOwner` and `PiShapes.bubbleAgent`, the shape `UserMessageBlock` already draws |
| Choices | `piInteractiveSurface` with `PiShapes.cardInner` |
| Approve and refuse | `PiPrimaryButton`, `PiSecondaryButton` |
