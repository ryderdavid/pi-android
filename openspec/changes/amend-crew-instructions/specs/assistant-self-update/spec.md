## ADDED Requirements

### Requirement: The crew's instructions
The assistant SHALL be able to read and propose changes to the shared instructions and card rules of his crew and to those of each specialist, under the same rules as for his own. Tools, approval rules, wallet, logins, outbox, firewall and allowed projects of a specialist MUST stay out of reach.

#### Scenario: A shared rule
- **WHEN** he proposes a line for the whole crew and the owner agrees to exactly that difference
- **THEN** every specialist works with it, and undo puts back what was there

#### Scenario: A specialist does not start with it
- **WHEN** a specialist does not start with the change
- **THEN** the change is taken back and the assistant is told

#### Scenario: Out of reach
- **WHEN** a target names a specialist's tools, a file or somebody who does not exist
- **THEN** it is refused without asking the owner

### Requirement: Existing side conversations
A side conversation SHALL follow a change from its next turn on. Work that is running MUST NOT be cut off by it.

#### Scenario: He writes in an old conversation
- **WHEN** the owner writes in a side conversation that began before the change
- **THEN** the answer follows the new instructions and the conversation is all there
