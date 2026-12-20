## ADDED Requirements

### Requirement: Canvas WebView fills its sheet container
The sandboxed `WebView` hosting an A2UI `Canvas` artifact SHALL use `MATCH_PARENT` width and height `layoutParams` so full-viewport (`100vh`) and flex-column HTML artifacts receive the full sheet height rather than collapsing scrollable regions under `WRAP_CONTENT`.

#### Scenario: Full-viewport flex canvas
- **WHEN** the owner opens an A2UI `Canvas` whose HTML uses `body { height: 100vh; display: flex; flex-direction: column }` with a `flex: 1` scrollable body
- **THEN** the WebView fills the sheet container and the scrollable middle region displays at full available height
