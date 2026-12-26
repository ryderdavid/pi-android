## ADDED Requirements

### Requirement: The agent asks yes or no with a card
The agent SHALL be taught to end a final reply that asks a yes or no question with a choice block of Yes and No, and SHALL be told that the answer is not permission for anything Rakazo must approve.

#### Scenario: A question
- **WHEN** the agent needs a yes or no answer to continue
- **THEN** its reply ends with the card, and the tap arrives as the owner's message

#### Scenario: Something to approve
- **WHEN** the next step sends, spends, books, changes or deletes something
- **THEN** the agent calls the tool and Rakazo asks the owner, without a card in its place
