## ADDED Requirements

### Requirement: Always allow, except payments
An approval SHALL offer the service's own standing answer when it is for an ordinary tool, in words that say what it covers, and SHALL NOT offer or accept one for a payment or for a kind of approval that is not known.

#### Scenario: Ordinary tool
- **WHEN** the owner chooses to always allow a tool
- **THEN** this action runs, Rakazo keeps the rule, and the card says what is always allowed and where to undo it

#### Scenario: Payment
- **WHEN** an approval is for a purchase, a paid web request or a tool whose name says that it pays
- **THEN** the card has only approve and refuse, and the daemon refuses a wider answer

#### Scenario: Changed meanwhile
- **WHEN** the action changed or was answered before the owner chose
- **THEN** no rule is made and the card shows its current state

#### Scenario: Older app or daemon
- **WHEN** either side does not know standing answers
- **THEN** the card has only approve and refuse, as before
