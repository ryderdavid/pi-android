## ADDED Requirements

### Requirement: Configurable chat text margins in Appearance settings
The Appearance screen SHALL provide a setting (`app.appearance.chatTextMargin`) to adjust horizontal margins on chat screen prose text, with discrete stops covering tighter through wider margins and defaulting to the existing standard page margin (`14 dp`). Changing the setting SHALL persist immediately and update both the Appearance live preview and the chat screen without restarting.

#### Scenario: Default preserves current layout
- **WHEN** the user has not changed the chat text margin setting
- **THEN** the setting defaults to `14 dp` and chat prose renders with the exact same horizontal inset as before

#### Scenario: Adjust margin in Appearance
- **WHEN** the user selects a wider or narrower stop in Settings → Appearance → Text Margins
- **THEN** the setting persists under `app.appearance.chatTextMargin`, the Appearance preview reflects the change immediately, and returning to chat shows prose text at the chosen horizontal margin

### Requirement: Bubble and card elements keep standard margins
Adjusting `app.appearance.chatTextMargin` SHALL affect only containerless assistant prose text (`AssistantText`). Bubble elements (user message bubbles and the floating compose bubble) and framed cards (tool cards, activity groups, thinking blocks, notices, and banners) MUST keep their existing horizontal margins unchanged.

#### Scenario: User bubble and composer unchanged
- **WHEN** the user sets chat text margins to a wide stop (for example `26 dp`)
- **THEN** assistant prose text insets to `26 dp` on each side while user message bubbles, the compose bubble, and tool/activity cards remain at their standard horizontal margins

#### Scenario: Rich blocks inside assistant prose stay within bounds
- **WHEN** an assistant message contains a code block, table, or Mermaid diagram under a wide text margin
- **THEN** the rich content fits cleanly inside the adjusted prose width without horizontal clipping or overflow
