## ADDED Requirements

### Requirement: The agent's words can be copied
Text written by the agent SHALL be selectable with a long press, with the same handles and menu as in any other chat. Buttons and cards MUST keep working as before.

#### Scenario: Copy part of a reply
- **WHEN** the owner presses and holds a word in a reply from the agent, extends the selection and taps Copy
- **THEN** exactly that text is on the clipboard

#### Scenario: Question with answers
- **WHEN** the owner presses and holds the text of a question
- **THEN** it can be selected, and a tap on an answer still sends that answer
