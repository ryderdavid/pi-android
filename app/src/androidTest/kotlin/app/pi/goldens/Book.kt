package app.pi.goldens

/** Every screen that has a golden. What has none is in design/goldens/missing.json, with the reason. */
internal fun book(): List<Golden> = listOf(agents(), artifacts(), research(), feed(), coding(), chat(), chatSheets(), chatExtras(), files(), fileSheets(), settings(), editors(), start(), cards(), unfolded()).flatten()
