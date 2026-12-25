## ADDED Requirements

### Requirement: Clear the conversation
The agent's page SHALL let the owner clear the conversation after he confirms it, and SHALL say what is deleted and what the agent keeps.

#### Scenario: Confirmed
- **WHEN** the owner confirms
- **THEN** the conversation is deleted in Rakazo, a running answer is stopped, and the empty chat is shown with any draft unchanged

#### Scenario: Cancelled
- **WHEN** the owner cancels or goes back
- **THEN** nothing is deleted

#### Scenario: What he keeps
- **WHEN** the conversation was cleared
- **THEN** his notes, files, instructions and check-ins are unchanged

#### Scenario: Failed
- **WHEN** the Mac or Rakazo does not carry it out
- **THEN** the owner is told that the chat was not cleared and can try again

#### Scenario: Older daemon
- **WHEN** the Mac runs a daemon that cannot clear
- **THEN** the page does not offer it
