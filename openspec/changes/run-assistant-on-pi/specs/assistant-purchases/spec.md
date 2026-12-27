## ADDED Requirements

### Requirement: Buy through the owner's wallet
The assistant SHALL pay with a card that Link issues for one shop and one amount after the owner approved it in Link.

#### Scenario: Bought
- **WHEN** the owner approves a request
- **THEN** the card is typed into that shop's page, the order is placed, and the assistant reports it as ordered only after the shop confirmed it

#### Scenario: Another site
- **WHEN** the page is not the shop the card was asked for
- **THEN** the card is not filled in

#### Scenario: Refused or expired
- **WHEN** the owner refuses, or does not answer until the request ends
- **THEN** nothing is bought and the amount does not count against a limit, if he has set one

### Requirement: The total he approved
The assistant SHALL NOT press a button that pays more than the owner approved.

#### Scenario: Same or lower
- **WHEN** the page shows a total up to the amount approved in Link for this shop
- **THEN** the button is pressed without a second question

#### Scenario: Higher or unclear
- **WHEN** the total is higher, in another currency or cannot be read
- **THEN** the owner sees shop, button and total, and decides

#### Scenario: Card the shop already has
- **WHEN** a purchase would use a card stored at the shop
- **THEN** the owner is asked before the button is pressed

### Requirement: Never twice
A purchase SHALL NOT be repeated because of a crash or an unclear result.

#### Scenario: Cut off at the button
- **WHEN** the assistant is cut off after pressing the button
- **THEN** it looks for the shop's confirmation and does not press again without the owner's yes

### Requirement: Optional spending limit
The owner SHALL be able to set a limit on purchases per day, week or month. It SHALL be off until he sets one, and only he can set, change or remove it.

#### Scenario: No limit set
- **WHEN** the owner has set no limit
- **THEN** no purchase is refused because of its amount, and each one still needs his yes

#### Scenario: Over the limit
- **WHEN** the owner has set a limit and a purchase would go over it
- **THEN** it is refused before he is asked, and he is told

#### Scenario: Asked in the chat
- **WHEN** the assistant tries to set, raise or remove the limit
- **THEN** it cannot

### Requirement: Card data stays hidden
Card number and security code SHALL NOT appear in the conversation, a log, or what the model gets to see.

#### Scenario: Page shows the number
- **WHEN** the assistant reads a page into which the card was typed
- **THEN** the number is hidden

### Requirement: Subscriptions
A payment that renews SHALL use a card with a limit per period, approved by the owner in Link.

#### Scenario: Ended
- **WHEN** the owner ends such a card
- **THEN** its stored number is deleted, and he is told that the subscription itself has to be cancelled at the shop
