## ADDED Requirements

### Requirement: The agent's words can be copied
A long press on a message in the agent chat SHALL open the same copy and selection sheet as in any other chat, without the actions that belong to a Pi session. Buttons and cards MUST keep working as before.

#### Scenario: Copy part of a reply
- **WHEN** the owner presses and holds a reply from the agent, chooses to select, marks a part and copies it
- **THEN** exactly that text is on the clipboard

#### Scenario: Question with answers
- **WHEN** the owner presses and holds the text of a question
- **THEN** the sheet opens for the question, and a tap on an answer still sends that answer
