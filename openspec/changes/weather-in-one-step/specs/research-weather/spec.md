## ADDED Requirements

### Requirement: The weather takes one step
A question about the weather now or in the next seven days SHALL be answered with one look-up and the owner's weather card.

#### Scenario: Tomorrow in a town
- **WHEN** he asks what the weather is like tomorrow in a town
- **THEN** one or two sentences answer that, and the card under them has every day with high, low, sky and chance of rain
- **AND** an official warning that is in force is on it

#### Scenario: A service does not answer
- **WHEN** the official warnings are not reached in time
- **THEN** the card comes without them
- **AND** the answer does not claim that there are none
