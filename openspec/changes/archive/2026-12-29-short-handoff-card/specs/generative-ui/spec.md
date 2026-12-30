## ADDED Requirements

### Requirement: A choice card remembers its answer
After the owner sent a choice, the card SHALL show what he picked and be locked, also when its row is made again and when the conversation is opened again.

#### Scenario: Scrolled away and back
- **WHEN** the owner sends the first of three options, scrolls away and comes back
- **THEN** the first is marked, the others are not, and nothing can be sent again

#### Scenario: He wrote something else
- **WHEN** his next message names none of the options
- **THEN** the card stays open
