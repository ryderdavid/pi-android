## ADDED Requirements

### Requirement: The focused agent at the top
The assistant's chat SHALL show only the agent that the owner is talking with at the top. The others SHALL be in the Team icon, and one that has an answer or needs the owner SHALL come out of it.

#### Scenario: Somebody else is done
- **WHEN** Silverbrook finishes while the owner talks with Tilly
- **THEN** Tilly stays at the top, and Silverbrook appears beside the Team icon

### Requirement: The right pronouns
The owner SHALL be able to set the pronouns of each of the team, and the app and the agents SHALL use them.

#### Scenario: Tilly is she
- **WHEN** the owner has set Tilly to she
- **THEN** the app writes "she" and "her" about Tilly, and the assistant is told so before his next message about her
