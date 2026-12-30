## ADDED Requirements

### Requirement: Pictures in the assistant's cards load by themselves
In the assistant's chat and in his specialists' conversations, a picture SHALL load without a tap when a web tool returned its exact address in that conversation. The Mac SHALL fetch it for the phone.

#### Scenario: Photos from a shop
- **WHEN** a card shows a photo whose address the assistant took from a shop's page
- **THEN** it loads at once, also after the app was restarted, and the shop sees the Mac and not the phone

#### Scenario: A picture from a mail
- **WHEN** the address stood in a mail that was read in the conversation
- **THEN** no request is made until the owner taps it

#### Scenario: An address that no tool returned
- **WHEN** a card holds an address that the assistant wrote himself
- **THEN** no request is made until the owner taps it

#### Scenario: It does not come
- **WHEN** a picture cannot be fetched
- **THEN** its place keeps its size and says so, and a tap tries again
