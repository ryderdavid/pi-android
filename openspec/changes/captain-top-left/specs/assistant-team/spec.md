## ADDED Requirements

### Requirement: The way back to the assistant
While somebody else has the word, the assistant SHALL stand at the top left of his chat with a back chevron, and one tap SHALL give him the word.

#### Scenario: Back
- **WHEN** the owner talks with Tweak and taps the assistant at the top left
- **THEN** the assistant moves to the middle, Tweak returns to the Team icon, and the next message goes to the assistant

#### Scenario: Somebody takes over
- **WHEN** Tweak gets the word
- **THEN** the assistant moves from the middle to the top left

#### Scenario: He works meanwhile
- **WHEN** the assistant himself works while somebody else has the word
- **THEN** a ring turns around his circle, and it does not turn when only somebody else works
