## Component inventory
Reuse PiListItemRow, PiTaskCheckboxGraphic, existing Canvas and paragraph/heading styles.

## Decisions
Use the body FirstBaseline minus the existing optical offset, not synthetic mixed-script text. Fall back to a font-relative center for non-text blocks. Preserve ordered rows, indentation and depth shapes.
