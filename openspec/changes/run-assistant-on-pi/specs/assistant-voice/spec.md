## ADDED Requirements

### Requirement: Listen to an answer
The owner SHALL be able to have an answer read aloud, and nothing SHALL be read aloud without him starting it.

#### Scenario: Answer with a card
- **WHEN** the owner plays an answer that holds a card or code
- **THEN** its text is read, and the card or code is not read out sign by sign

#### Scenario: Not reachable
- **WHEN** the voice service cannot be reached or its limit is used up
- **THEN** the app says so, and the chat works as before

### Requirement: Talk with the assistant
The owner SHALL be able to speak with the assistant and hear its answers, with everything said also in the chat as text.

#### Scenario: Interrupt
- **WHEN** the owner speaks or taps while an answer is read
- **THEN** the voice stops and he is listened to

#### Scenario: Approval while talking
- **WHEN** an action needs his yes during a spoken conversation
- **THEN** he is told that a card waits, and a spoken yes does not approve it

### Requirement: Key and sound
The key of the voice service SHALL stay on the Mac, and recordings SHALL NOT be kept.

#### Scenario: After a conversation
- **WHEN** a spoken conversation has ended
- **THEN** its text is in the chat and no recording is stored on the phone or the Mac
