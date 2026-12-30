## ADDED Requirements

### Requirement: Buttons as light as elsewhere
Buttons in the coding sessions card SHALL have the size of those in Feed and the builds card. Their touch area SHALL be at least 48 dp high, and their text SHALL NOT be cut when the text size is large.

#### Scenario: Tap beside the drawn button
- **WHEN** the owner taps just above the drawn edge of a button
- **THEN** the button is pressed

#### Scenario: Large text
- **WHEN** the text size is doubled
- **THEN** the button grows with its text

### Requirement: The frame of the lists around it
The coding sessions card SHALL have the frame, ground and dividers of the builds card and the session lists.

#### Scenario: Beside the builds card
- **WHEN** both are on the page
- **THEN** their corners, edges and ground are the same

### Requirement: No glow in lists
The main buttons of the coding sessions card, Builds and Feed cards SHALL have the lit surface of the send button and draw nothing outside their own shape.

#### Scenario: Close to a divider
- **WHEN** a divider or the edge of the card is close below such a button
- **THEN** the ground between them is even, and nothing is cut
