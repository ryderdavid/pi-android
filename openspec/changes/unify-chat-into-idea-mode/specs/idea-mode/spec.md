## ADDED Requirements

### Requirement: One session type
The app SHALL offer a single kind of session. There SHALL be no Chat | Code switch, and no session SHALL hide the terminal, files, shell input or any tool because of its workspace.

#### Scenario: Welcome screen
- **WHEN** the owner opens an empty session while paired with a Mac Studio
- **THEN** no Chat | Code control is shown, and a folder chip names the current folder and opens the folder picker

#### Scenario: Former Chat session
- **WHEN** the owner opens a session in the Scratch folder
- **THEN** the top bar shows Terminal and Files and the composer shows the shell button, as in any project session

### Requirement: Idea mode control
The composer SHALL show a light bulb control immediately after the model and thinking capsule whenever the session supports Idea mode. A tap SHALL toggle Idea mode for the current session with haptic feedback; a long press SHALL open a sheet that explains the mode and states its prompt cost. Off SHALL be an outline icon; on SHALL be a lit chip labelled "Idea", in a colour that is neither the accent nor a thinking-level colour.

#### Scenario: Turn on
- **WHEN** Idea mode is off and the owner taps the bulb
- **THEN** the chip lights and shows "Idea", and the next turn runs with Idea mode on

#### Scenario: Toggle while a turn is running
- **WHEN** the owner taps the bulb while Pi is replying
- **THEN** the running turn is not interrupted and the change applies from the next turn

#### Scenario: Session without support
- **WHEN** the session's host does not report Idea mode (an older daemon)
- **THEN** no bulb is shown and the composer is otherwise unchanged

#### Scenario: Accessibility
- **WHEN** a screen reader focuses the bulb
- **THEN** it announces "Idea mode" and whether it is on or off, in the app's language

### Requirement: What Idea mode teaches
While Idea mode is on, the session's system prompt SHALL include the `pi-ui` block grammar, the `a2ui` surface instructions, and guidance to lead with prose and use a visual where a comparison, sequence, quantity, layout or decision is being described, including Mermaid diagrams and maths. While it is off, none of that text SHALL be in the prompt. Idea mode SHALL NOT remove or restrict any tool.

#### Scenario: On in a project session
- **WHEN** Idea mode is on and the owner asks how two approaches differ
- **THEN** the model may answer with a comparison block between its ordinary tool calls, and reading, editing and running commands work as before

#### Scenario: Off
- **WHEN** Idea mode is off
- **THEN** the system prompt contains no `pi-ui` or `a2ui` instructions

#### Scenario: Blocks render regardless
- **WHEN** an answer contains a `pi-ui` or `a2ui` fence while Idea mode is off
- **THEN** the block is drawn as it would be with Idea mode on

### Requirement: Idea mode is per session and survives resume
The Idea mode state SHALL belong to the conversation, SHALL be stored with it, and SHALL be restored when the conversation is reopened, reattached or moved to another daemon process.

#### Scenario: Resume
- **WHEN** the owner turns Idea mode on, leaves, and reopens the conversation later
- **THEN** the bulb is lit and the next turn runs with Idea mode on

#### Scenario: Two sessions
- **WHEN** Idea mode is on in session A and the owner opens session B where it was never turned on
- **THEN** the bulb in B is off, and it is still on when the owner returns to A

### Requirement: Defaults
A new session in the Scratch folder SHALL start with Idea mode on. A new session in any other folder SHALL start with Idea mode off.

#### Scenario: New Scratch session
- **WHEN** the owner starts a new session in Scratch
- **THEN** the bulb is lit, the composer placeholder invites exploring, and starter chips are shown under the greeting

#### Scenario: New project session
- **WHEN** the owner starts a new session in a project folder
- **THEN** the bulb is off and the welcome screen shows no starter chips

### Requirement: On-device sessions
On-device sessions SHALL offer the same control. With Idea mode on they SHALL be taught the `pi-ui` grammar and `a2ui` surfaces without agent functions or the research tool. Adding this SHALL NOT add cold-start work.

#### Scenario: Local session
- **WHEN** the owner turns Idea mode on in an on-device session
- **THEN** answers can contain blocks and surfaces, and no research tool is offered

#### Scenario: Cold start
- **WHEN** the app cold starts with Idea mode off
- **THEN** the startup performance guards pass unchanged
