## ADDED Requirements

### Requirement: Yes or no questions come with a card
With Idea mode on or off, the prompt SHALL ask for a `choice` block with the options Yes and No whenever a final message asks the owner a question that yes or no answers, however short the message is.

#### Scenario: Short offer
- **WHEN** a one-sentence reply asks whether the agent should do something
- **THEN** it ends with a choice block whose title is the whole question and whose options are Yes and No

#### Scenario: Another card already asks
- **WHEN** the message has a Confirm, a plan review or a progress report with a button
- **THEN** no yes or no card is added

#### Scenario: Nothing to ask
- **WHEN** the reply has no question for the owner
- **THEN** no card is drawn and no question is added for its sake
