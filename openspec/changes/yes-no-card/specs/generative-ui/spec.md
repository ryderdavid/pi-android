## ADDED Requirements

### Requirement: Yes or no card
The app SHALL draw a single-pick choice block whose only options are Yes and No as a card in the conversation with the whole question and both buttons side by side, and one tap SHALL send that answer as the owner's message.

#### Scenario: One tap
- **WHEN** the owner taps Yes
- **THEN** "Yes" is sent once as an ordinary message and the card shows that answer

#### Scenario: Answered another way
- **WHEN** the owner types or says something else instead
- **THEN** the card locks

#### Scenario: Reopened chat
- **WHEN** a chat with an answered card is opened again
- **THEN** the card still shows its answer and cannot send

#### Scenario: Other choices
- **WHEN** a choice has other options, details or allows several picks
- **THEN** it keeps its rows and Send button
