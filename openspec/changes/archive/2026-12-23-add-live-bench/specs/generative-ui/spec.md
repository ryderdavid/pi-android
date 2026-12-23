## ADDED Requirements

### Requirement: Shortlist component
The catalog SHALL include a `Shortlist` that filters its items against a numeric limit on the device, without a model turn.
#### Scenario: Dragging the limit
- **WHEN** the owner drags the limit below an item's amount
- **THEN** the item is dimmed at once and says how far over it is, and no message is sent
#### Scenario: Choosing
- **WHEN** the owner selects an item and submits
- **THEN** one `shortlist.submit` action carries the item id and the limit
