## Purpose

Add the owner's Rakazo assistant to Pi Studio as one ongoing chat at the top of Sessions, with its own minimal screen, live replies, unprompted messages, approvals and an animated character whose page opens when tapped. The Mac daemon holds the Rakazo sign-in and relays everything to the phone.

## ADDED Requirements

### Requirement: Open the agent page
The system SHALL replace the conversation with the agent's page when the character is tapped

#### Scenario: Open the agent page
- **WHEN** the owner taps the character and then goes back
- **THEN** the page opens and the conversation returns at the same place with its draft kept

### Requirement: Page contents
The system SHALL show pending approvals first, then next check-in, open work, notes, files, computer, approval mode and interruption hours, with those hours described as guidance the app does not enforce

#### Scenario: Page contents
- **WHEN** the agent page opens
- **THEN** each row shows its current value or says that it is unavailable

### Requirement: Unfolded layout
The system SHALL show the agent page beside the conversation on the unfolded screen

#### Scenario: Unfolded layout
- **WHEN** the owner unfolds or folds the phone
- **THEN** the layout changes without losing the draft or reading position
