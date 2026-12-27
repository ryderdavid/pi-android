## ADDED Requirements

### Requirement: Browser approvals in words
An approval for steps in the agent's browser SHALL list every step in order and in words, and SHALL show the service's own text whenever a step is not fully understood.

#### Scenario: Known steps
- **WHEN** the agent asks to fill in a field and click
- **THEN** the card shows the full text that is typed and that a control is clicked, without JSON

#### Scenario: Unknown or cut off
- **WHEN** a step has an unknown kind or key, or the list was cut off
- **THEN** the card shows the details as the service wrote them

#### Scenario: The automatic check gave no answer
- **WHEN** the service asks because its checker timed out or failed
- **THEN** the card says in plain words that the automatic check did not finish
