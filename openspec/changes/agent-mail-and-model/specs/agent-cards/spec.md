## ADDED Requirements

### Requirement: Important mail
The system SHALL provide a card for mail that needs the owner, which leads with what is asked of him, SHALL let him answer each mail by itself, and SHALL NOT send mail.

#### Scenario: Arrives
- **WHEN** the card arrives
- **THEN** each mail shows what to do, who asks and by when, the first is open with a quote from the mail, and how many were looked at is shown

#### Scenario: Next steps from the agent
- **WHEN** a mail is open
- **THEN** its buttons are the next steps the agent wrote for that mail, in his words and order, and the app adds none of its own

#### Scenario: A renewal
- **WHEN** the mail announces that a subscription renews
- **THEN** the agent offers outcomes such as letting it renew or cancelling it, and no reply

#### Scenario: Something to write
- **WHEN** the owner chooses a step that comes with a text
- **THEN** he can change the text in the card, and the agent gets it as it then is

#### Scenario: Something else
- **WHEN** none of the steps fits
- **THEN** the owner can say in his own words what to do with that mail

#### Scenario: No steps
- **WHEN** the agent wrote no steps for a mail
- **THEN** the card offers to ask him what can be done, and guesses nothing

#### Scenario: Several answers
- **WHEN** the owner decided one mail
- **THEN** that mail shows the chosen step in the agent's words, also after a restart, the next one opens, and the others can still be answered

#### Scenario: Left out
- **WHEN** the agent says what he left out
- **THEN** the owner can see the groups in the card, with the steps the agent offers for them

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
