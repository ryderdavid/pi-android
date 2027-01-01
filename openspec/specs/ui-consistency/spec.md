# ui-consistency Specification

## Purpose

What every screen shares: its parts, its spacing and shapes, and how content passes behind floating controls.

## Requirements

### Requirement: Shared composer parts
Every message box in the app SHALL be drawn from the same surface, rim, text style, Send and Stop parts.

#### Scenario: One line
- **WHEN** a message box holds one line or its placeholder
- **THEN** the text is centred on the button beside it at every text size and typeface

#### Scenario: Main composer unchanged
- **WHEN** the main composer is drawn after the parts were extracted
- **THEN** it looks the same as before

### Requirement: Screens are built from shared parts
CI SHALL fail when code outside the shared component and theme folders adds its own shadow, gradient, colour, text size, corner radius, text field or stock Material control without a written reason.

#### Scenario: Something new is drawn by hand
- **WHEN** a screen adds one of these beyond what is recorded for its file
- **THEN** the guard fails, names the line and names the shared part to use

#### Scenario: Recorded uses become fewer
- **WHEN** a file has fewer than recorded
- **THEN** the guard asks to lower the record, and never raises one by itself

### Requirement: Even space around text
Text of several lines SHALL have the same space above its first line as below its last, and the same distance between all its lines, in every typeface and text size.

#### Scenario: A bubble of several lines
- **WHEN** a message bubble holds several lines in Plex or the system typeface at 90, 100 or 130 percent
- **THEN** the space above and below the text differs by at most 3 dp

### Requirement: Message boxes do not glow
A message box SHALL NOT cast light or shadow below its lower edge, and SHALL show focus with a rim in the accent colour.

#### Scenario: Keyboard open
- **WHEN** the owner writes in any message box
- **THEN** the space between the box and the keyboard has the page's own colour

#### Scenario: Working
- **WHEN** a turn is running
- **THEN** the rim breathes and nothing glows around the box

### Requirement: Round buttons beside a message box
A round button beside a message box SHALL have the accent colour whenever it can be pressed. The flat disc is for one that cannot be.

#### Scenario: Mic at rest
- **WHEN** the assistant's message box is empty and voice is off
- **THEN** the mic has the accent colour, like Send with text

#### Scenario: Listening
- **WHEN** the assistant listens
- **THEN** the button has the accent colour and shows a square, which sends what was said
- **AND** the strip above it ends in a cross, which drops it

### Requirement: Send and Stop can be found by name
Send and Stop in every message box SHALL be exposed to accessibility services as buttons with their name as content description, and as disabled when they cannot be pressed. While a chat works and its message box offers Steer and Follow-up in place of Send, Steer SHALL be the button named "Send", with "Steer" as the description of its action.

#### Scenario: Another app looks for Send
- **WHEN** there is text in any message box and an accessibility service looks for a button named "Send"
- **THEN** it finds exactly one, enabled and with a click action

#### Scenario: Another app looks for Send while the chat works
- **WHEN** a chat works, there is text in its message box, and an accessibility service presses the button named "Send"
- **THEN** it finds exactly one, and the message is sent as Steer

#### Scenario: Message box shown as a picture
- **WHEN** Sessions shows the message box as a picture
- **THEN** it offers no button named "Send"

### Requirement: Card group rows centre their content
A card group row that is taller than its content SHALL place the content in its vertical middle.

#### Scenario: One-line name in the folder picker
- **WHEN** a project's name takes one line and the row is at its minimum height
- **THEN** the space above and below the name is equal

### Requirement: One menu
Every small menu SHALL be drawn by the shared menu, with icons from the app's icon set, rows of at least 48 dp that grow with the text, and shape and sizes from theme tokens.

#### Scenario: A current choice
- **WHEN** a menu offers choices of which one is current
- **THEN** that row has the accent colour, a tint and a check, is announced as selected, and is in view when the menu opens

#### Scenario: More rows than fit
- **WHEN** a menu has more rows than fit
- **THEN** it scrolls and fades at each edge where it goes on

#### Scenario: Deleting
- **WHEN** a menu has an action that deletes something
- **THEN** that row has the error colour

### Requirement: A menu stands clear of its anchor
A menu SHALL stay inside the screen and SHALL NOT cover the control it belongs to while either side has room for it.

#### Scenario: Choosing a project
- **WHEN** the owner taps the project in the start bar
- **THEN** the menu stands above the whole bar

### Requirement: Fades and rings come from shared parts
Screen files SHALL NOT place their own fades or draw rings around parts, whatever was recorded before, unless the reason is written where it is done.

#### Scenario: A recorded fade is made larger
- **WHEN** a screen file places a scrim itself without a written reason
- **THEN** the guard fails, also if the file had one before

### Requirement: Which cards are split
A group of settings SHALL be split into cards 2 dp apart. A list of sessions, builds or changes SHALL be one card with thin lines.

#### Scenario: A new settings page
- **WHEN** a page gets a group of settings
- **THEN** it uses `PiCardGroup`

### Requirement: Content passes behind floating parts
On a page with controls that stay while its content scrolls, the content SHALL pass behind them and fade out, at the top and at the bottom, in the same way as in the chats. It MUST NOT end at a visible edge, and at rest its first and last lines SHALL be clear.

#### Scenario: A list below filters
- **WHEN** the owner scrolls the list of chats, the changes, his team, the feed or the artifacts
- **THEN** the rows fade out behind the controls at the top, and behind the entry field where there is one

#### Scenario: A scrim drawn by hand
- **WHEN** a screen draws its own scrim
- **THEN** the guard fails and names the shared part

#### Scenario: A spacing that has a name
- **WHEN** a screen writes a spacing as a number although the scale has a name for it
- **THEN** the guard fails and gives the name
