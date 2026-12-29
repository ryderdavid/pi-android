## ADDED Requirements

### Requirement: An element can open a web page
A part of an element SHALL be able to open a web page on a tap. The tap MUST NOT send anything to the assistant, change the card or count as an approval. The host MUST be visible.

#### Scenario: Three products
- **WHEN** the owner taps one of three products
- **THEN** the page of that product opens, and Back returns to the same place in the chat

#### Scenario: An app without the block
- **WHEN** the installed app has not named the block
- **THEN** the card shows the same content without a link

### Requirement: Addresses come from the data
An address MUST be https with a plain host name, and MUST come from the data of the card.

#### Scenario: Refused
- **WHEN** a definition holds an address, or a card holds one that is not https
- **THEN** it is refused with the reason

#### Scenario: No address
- **WHEN** the data of a product has no address
- **THEN** the product is shown without a link

#### Scenario: An address that carries more
- **WHEN** an address has a query that no web tool returned
- **THEN** the owner sees the full address and is asked before it opens
