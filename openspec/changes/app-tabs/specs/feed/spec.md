## MODIFIED Requirements

### Requirement: The feed has its own view
With a Mac connected that has an assistant, the app's bar SHALL offer Feed. Sessions SHALL NOT contain the feed or its items.

#### Scenario: Something new
- **WHEN** items arrived since the owner last opened the feed
- **THEN** the tab carries a dot on every page until he opens it

#### Scenario: No assistant
- **WHEN** no Mac with an assistant is connected
- **THEN** Feed is not offered

#### Scenario: A release in the feed
- **WHEN** the owner opens the chat that a release belongs to, and then goes back
- **THEN** he is in the feed again
