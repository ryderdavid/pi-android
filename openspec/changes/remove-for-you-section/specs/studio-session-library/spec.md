## ADDED Requirements

### Requirement: Sessions screen omits the "For you" briefing feed
When connected to a Mac Studio, the Sessions screen SHALL NOT display a "For you" briefing section above workspace groups and SHALL NOT fetch `/api/v1/control/heartbeat` on open.

#### Scenario: Paired Mac with unread briefings
- **WHEN** the owner is paired to a Mac Studio whose heartbeat endpoint has unread cards and opens the Sessions screen
- **THEN** the list starts directly with the workspace groups and shows no "For you" header, briefing rows, or "Briefings unavailable" caption

#### Scenario: Unpaired or offline Mac
- **WHEN** the owner opens the Sessions screen without a reachable Mac Studio
- **THEN** no heartbeat request is attempted and no briefing status text appears
