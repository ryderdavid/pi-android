## MODIFIED Requirements

### Requirement: See him drive in the chat
While the agent uses his browser or desktop, his chat SHALL show his live screen unless the owner minimized it for this run.

#### Scenario: He starts
- **WHEN** the agent opens a page in his browser while his chat is on screen
- **THEN** one slim row appears above the message box, with his live screen in small

#### Scenario: He asks about what is there
- **WHEN** he explicitly requests help on the screen
- **THEN** the owner can open the screen from the help request even if minimized

#### Scenario: Unfold and fold
- **WHEN** the owner taps the row
- **THEN** the picture becomes as wide as the chat, without loading again, and another tap folds it

#### Scenario: Full screen
- **WHEN** the owner taps the unfolded picture
- **THEN** the full screen opens, where he can take control, and the tap does nothing on the agent's screen

#### Scenario: Typing
- **WHEN** the keyboard is open
- **THEN** the row is folded

#### Scenario: Next time
- **WHEN** the agent has stopped using his screen and starts again
- **THEN** the row is folded again

#### Scenario: Not driving
- **WHEN** the agent finishes his turn or goes more than three seconds without screen activity and has no screen help pending
- **THEN** nothing is shown and his computer is not kept awake

#### Scenario: Screenshots
- **WHEN** the owner asks to see what the agent is doing
- **THEN** the agent can direct the owner to the computer view without assuming it is expanded

[1 more lines in file. Use offset=115 to continue.]
#### Scenario: Minimize
- **WHEN** the owner minimizes the live view
- **THEN** only a monitor button remains in its place during screen use and the viewer disconnects without stopping work

#### Scenario: Restore
- **WHEN** the owner taps that button
- **THEN** the folded live view returns

#### Scenario: Pause in the same run
- **WHEN** screen work resumes in the same minimized run
- **THEN** only the button returns, including after rotation
