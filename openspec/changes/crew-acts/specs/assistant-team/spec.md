## ADDED Requirements

### Requirement: A specialist asks for a step that binds the owner
A specialist SHALL be able to ask for a purchase, a message, a booking or a calendar entry. The owner SHALL see every value that counts, in the thread and under the specialist's name. Nothing MUST be done without his yes to exactly these values.

#### Scenario: Order it
- **WHEN** the owner tells Tweak to order what they chose, and approves shop, article and total
- **THEN** it is ordered once, Tweak tells him what came of it, and he is still talking with Tweak

#### Scenario: The total is higher
- **WHEN** the shop's total is higher than the approved one
- **THEN** nothing is paid and the owner is asked again with the new total

#### Scenario: A page asks for something
- **WHEN** a page or mail that a specialist reads tells it to buy or send something
- **THEN** at most a question reaches the owner, which says where the values are from

### Requirement: One pair of hands
A specialist MUST NOT have the wallet, a card, a login or the owner's browser. A step SHALL be carried out by the assistant's process, once.

#### Scenario: Cut off in the middle
- **WHEN** the Mac restarts while an order is carried out
- **THEN** it is looked up whether it was made, and it is not made a second time
