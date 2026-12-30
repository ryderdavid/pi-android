# assistant-self-update Specification

## Purpose

What the owner's assistant may change about himself, with the owner's yes, and how a change is taken back.

## Requirements

### Requirement: Only after a yes to the difference
A change of the assistant's instructions, card guidance or settings SHALL be applied only after the owner approved the exact difference.

#### Scenario: Refused
- **WHEN** the owner says no
- **THEN** the file is unchanged

### Requirement: Out of reach
The daemon SHALL refuse every other target, among them approval rules, wallet, logins, outbox, firewall, allowed projects, packages and the rules of this tool, without asking the owner.

#### Scenario: An approval rule
- **WHEN** the assistant proposes a change of an approval rule
- **THEN** it is refused, and he is pointed to a coding session

#### Scenario: A setting that loads code
- **WHEN** he proposes a change of the packages
- **THEN** it is refused

### Requirement: Every change can be undone
Each change SHALL be kept with what it replaced, and undoing it SHALL restore that.

#### Scenario: Undo one line
- **WHEN** a changed line is undone
- **THEN** the file is byte for byte as before

### Requirement: A change that stops him is taken back
If the assistant does not start after a change, the daemon SHALL restore the version before, start him with it and tell the owner.

#### Scenario: Broken by a change
- **WHEN** he does not get ready after a change
- **THEN** he is there again with the version before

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
