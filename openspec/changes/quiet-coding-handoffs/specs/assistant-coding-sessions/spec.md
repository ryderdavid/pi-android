## ADDED Requirements

### Requirement: A handoff is one line in his chat
The assistant's chat SHALL show a coding session as one line under his words, with how it stands now. Messages between him and the session, and reports, MUST NOT appear there.

#### Scenario: Handed over
- **WHEN** he has opened a session
- **THEN** the line names it, and pressing it opens the coding chat

#### Scenario: They talk
- **WHEN** the session asks him something and he answers
- **THEN** his chat, its unread mark and its notifications stay as they were

### Requirement: They talk without the owner
After the owner has allowed a session, it and the assistant SHALL be able to write to each other without a question to him. The assistant's word MUST NOT count as the owner's approval.

#### Scenario: A question
- **WHEN** the session asks and ends its turn
- **THEN** it counts as working, and the answer starts its next turn

#### Scenario: No answer
- **WHEN** ten minutes pass
- **THEN** the session is told to go on without one

#### Scenario: In circles
- **WHEN** 20 messages went by without a word of the owner
- **THEN** both are refused until he writes in the coding chat or lets them go on

### Requirement: The owner sees and stops it
The coding chat SHALL show that they are connected and what they said, and let him pause, resume and end it.

#### Scenario: Paused
- **WHEN** he pauses
- **THEN** nothing is delivered to either side until he resumes, and replies are kept
