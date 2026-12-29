## Context
Both cards were in one `LazyColumn` item, so `Arrangement.spacedBy(10.dp)` did not apply between them.

## Decisions
Give each card its own item, instead of adding a spacer that could drift from the list's gap.

## Component inventory
`DetailLink`, unchanged. Nothing new is drawn.
