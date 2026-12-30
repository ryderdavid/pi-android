## ADDED Requirements

### Requirement: The focused agent at the top
The assistant's chat SHALL show only the agent that the owner is talking with at the top. The others SHALL be in the Team icon, and one that has an answer or needs the owner SHALL come out of it.

#### Scenario: Somebody else is done
- **WHEN** Shellington finishes while the owner talks with Tweak
- **THEN** Tweak stays at the top, and Shellington appears beside the Team icon

### Requirement: The right pronouns
The owner SHALL be able to set the pronouns of each of the team, and the app and the agents SHALL use them.

#### Scenario: Tweak is she
- **WHEN** the owner has set Tweak to she
- **THEN** the app writes "she" and "her" about Tweak, and the assistant is told so before his next message about her
