## REMOVED Requirements

### Requirement: Persistent list-only controls
**Reason**: The controls are in the top bar.
**Migration**: See "List controls in the top bar" and "View menu".

### Requirement: Preserve native controls and session behavior
**Reason**: There is no bottom row of controls any more.
**Migration**: See "List controls in the top bar".

### Requirement: Adaptive layout and keyboard safety
**Reason**: The field is in the top bar, away from the keyboard.
**Migration**: None.

## ADDED Requirements

### Requirement: List controls in the top bar
In the list view the top bar SHALL have, from left to right, the overflow menu, search, view and new session, the last being the chat header's own control. New session SHALL request exactly one session and return to the chat.

#### Scenario: Search
- **WHEN** the owner taps search
- **THEN** the top bar becomes the search field with the keyboard open, and back returns to the list without closing the drawer

#### Scenario: Tree
- **WHEN** the owner switches to Tree
- **THEN** the list's search, view and new session controls are not shown

### Requirement: View menu
The view control SHALL offer Recent or By project, This project only and Named only, and with By project the order of projects and of the chats within them. Filters that are on SHALL be visible above the list and removable there.

#### Scenario: Filter
- **WHEN** the owner turns on Named only and closes the menu
- **THEN** a chip and the count are above the list, and tapping the chip shows all chats again
