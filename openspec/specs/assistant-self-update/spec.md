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
