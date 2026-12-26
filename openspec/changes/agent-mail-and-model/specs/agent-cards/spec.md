## ADDED Requirements

### Requirement: Important mail
The system SHALL provide a card for mail that needs the owner, which leads with what is asked of him, SHALL let him answer each mail by itself, and SHALL NOT send mail.

#### Scenario: Arrives
- **WHEN** the card arrives
- **THEN** each mail shows what to do, who asks and by when, the first is open with a quote from the mail, and how many were looked at is shown

#### Scenario: Write a reply
- **WHEN** the owner chooses to write a reply and the agent included a draft
- **THEN** the draft can be changed in the card, and "Ask him to send it" gives the agent the text as it then is

#### Scenario: No draft
- **WHEN** the agent included no draft
- **THEN** the button asks him for one

#### Scenario: Several answers
- **WHEN** the owner decided one mail
- **THEN** that mail shows the decision, also after a restart, the next one opens, and the others can still be answered

#### Scenario: Left out
- **WHEN** the agent says what he left out
- **THEN** the owner can see the groups in the card and ask to look through them

#### Scenario: Nothing important
- **WHEN** no mail needs the owner
- **THEN** the card shows only what was left out

### Requirement: Cards the Mac's model closed wrongly
The daemon SHALL make a card in the agent's reply drawable when only closing brackets, its last line or the actions of the mail card are wrong or missing, and SHALL leave every other text unchanged.

#### Scenario: Wrong order
- **WHEN** a card ends with its closing brackets in the wrong order
- **THEN** the phone receives it with the same content and is able to draw it

#### Scenario: Sound
- **WHEN** a card can be read as it is
- **THEN** it is passed on unchanged
