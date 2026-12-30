## ADDED Requirements

### Requirement: Whoever answers has the word
When a specialist brings back a result, it SHALL have the word: the owner's next message goes to it directly, and the row and the message box show it. This MUST NOT happen while the owner is writing or is with somebody else.

#### Scenario: Tweak answers
- **WHEN** the assistant has the word and Tweak's result arrives
- **THEN** Tweak is marked, the message box names him, and the owner's reply reaches him without the assistant

#### Scenario: Another one finishes
- **WHEN** Shellington finishes while the owner is with Tweak
- **THEN** the word stays with Tweak, and a line says that Shellington waits

### Requirement: One thread
What the owner and any of them say to each other SHALL stand in one conversation in the order in which it was said, with a line where the speaker changes.

#### Scenario: Reading back
- **WHEN** the owner scrolls up after talking with two specialists
- **THEN** both exchanges are there in their order, also after the app was started again

### Requirement: The subject decides
A message that clearly belongs to somebody else SHALL go there, and the thread SHALL say so with a way to take it back. In doubt it MUST stay where it is.

#### Scenario: He changes the subject
- **WHEN** he asks about Saturday while he is with Tweak
- **THEN** Peso gets the message, and "Keep with Tweak" gives it back

#### Scenario: The model does not answer
- **WHEN** the small model is late or fails
- **THEN** the message goes to the one who has the word

### Requirement: A tap changes who has the word
A tap on somebody in the row SHALL give it the word and bring its work into the thread, while the row and the message box stay in place.

#### Scenario: Tap on Shellington
- **WHEN** the owner taps Shellington
- **THEN** his work stands at the end of the thread and the message box names him

### Requirement: The assistant knows what was settled
When the word leaves a specialist, the assistant SHALL hear in at most three sentences what was settled, without a turn of his.

#### Scenario: A question about it later
- **WHEN** the owner asks the assistant about it afterwards
- **THEN** he can answer without asking the specialist
