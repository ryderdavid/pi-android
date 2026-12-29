# Spec Delta

## ADDED Requirements

### Requirement: Text in a one-line field is centred
A text field whose minimum height has no room for a second line SHALL place a single line of text in its vertical middle, also when the field can grow. A field with room for more lines SHALL start its text at the top.

#### Scenario: Optional note in the plan card
- **WHEN** the note is empty or one line long
- **THEN** the space above and below the text is equal

#### Scenario: Tall writing box
- **WHEN** a growing field has room for several lines and holds one
- **THEN** the text is at the top
