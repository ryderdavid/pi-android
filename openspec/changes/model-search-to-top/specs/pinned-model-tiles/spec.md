## MODIFIED Requirements

### Requirement: Pinned models are tiles above search
The chat's model picker SHALL show the pinned models as tiles in three columns above search, most recently pinned first. Tapping a tile SHALL choose the model. The tiles SHALL scroll with the list while search stays visible and never covers what stands below the list.

#### Scenario: Opening the picker
- **WHEN** the owner opens the picker with six pinned models
- **THEN** two rows of three tiles stand above search, and the one in use is marked

#### Scenario: More favorites than fit
- **WHEN** the tiles need more height than the list has
- **THEN** search stands at the bottom of the list, above the note and the buttons, and the tiles scroll behind it

#### Scenario: Nothing pinned
- **WHEN** no listed model is pinned
- **THEN** search is at the top

## ADDED Requirements

### Requirement: Search covers the picker
When the owner taps search in the chat's model picker, the field SHALL slide to the top of the sheet and, with the models below it, cover title, tiles, note and buttons.

#### Scenario: Tapping search
- **WHEN** the owner taps search
- **THEN** only search, all models and the keyboard are visible

#### Scenario: Typing
- **WHEN** the owner types
- **THEN** the models that match are shown below search, or a card saying that none do

#### Scenario: Back with nothing typed
- **WHEN** the keyboard is closed and search is empty
- **THEN** the tiles are back and search is in its place

#### Scenario: Back with a text
- **WHEN** the owner closes the keyboard with a text in search
- **THEN** the results stay, and the next Back empties search and brings the tiles back without closing the sheet
