## ADDED Requirements

### Requirement: A card is drawn while no phone shows the assistant
The daemon SHALL accept a client that only draws cards, SHALL ask it before any phone, and SHALL say in the answer who drew.

#### Scenario: Nobody is looking
- **WHEN** a card is to be drawn, no phone shows the assistant's chat and a drawing client is connected
- **THEN** the drawing client draws it, and the answer names it as the one who drew

#### Scenario: Only a phone
- **WHEN** no drawing client is connected and a phone shows the chat
- **THEN** the phone draws it, as before

#### Scenario: What a drawing client hears
- **WHEN** the assistant writes, asks for a place or shows a card
- **THEN** the drawing client is sent none of it, and the owner is not taken to be looking

### Requirement: A card is drawn in each of its states
A request to draw SHALL be able to name which tab is in front and that every Fold is open, and an app that draws that state SHALL say so in its answer.

#### Scenario: The second tab
- **WHEN** a card with two tabs is asked for with the second in front and Folds open
- **THEN** the picture shows the second tab with its Folds open, and the answer repeats the state

#### Scenario: An app from before
- **WHEN** an app that does not know states is asked for one
- **THEN** it draws the card as it opens and its answer names no state

### Requirement: Only the designer of the crew has cards drawn
The daemon SHALL answer a request to draw from the one specialist that the assistant's folder names as designer, and from no other specialist.

#### Scenario: The designer
- **WHEN** the named specialist asks for a card to be drawn
- **THEN** it gets the pictures

#### Scenario: Another specialist
- **WHEN** any other specialist asks
- **THEN** nothing is drawn
