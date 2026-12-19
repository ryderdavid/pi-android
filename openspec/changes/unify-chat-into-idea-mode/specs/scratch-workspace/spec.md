## ADDED Requirements

### Requirement: Scratch replaces Chat
The Mac Studio SHALL provide one default workspace, shown as "Scratch", for conversations that belong to no project. It SHALL use the folder the owner configured for Chat, or the previous default when none is configured, and SHALL keep the previous Chat conversations. A Scratch session SHALL be an ordinary Pi session with its normal tools, terminal and files.

#### Scenario: Existing conversations
- **WHEN** the owner upgrades and opens the Sessions list
- **THEN** every former Chat conversation is listed under Scratch and opens with its transcript intact

#### Scenario: Tools
- **WHEN** the owner asks Pi to save a note from a Scratch session
- **THEN** Pi writes the file in the Scratch folder with its ordinary tools

#### Scenario: Older app build
- **WHEN** an older app build opens the `knowledge` workspace on the new daemon
- **THEN** it gets a working session and no command is refused for being outside a read-only policy

### Requirement: Folder personas
A new session SHALL start with the model and thinking level set in the Pi settings of the folder it is started in, falling back to the owner's general default when the folder sets none. Scratch SHALL have its own such settings, and the daemon SHALL treat the Scratch folder as trusted so they apply without a trust prompt. Changing the model or thinking level inside a session SHALL NOT change the folder's persona. A resumed or moved conversation SHALL keep the model it was using.

#### Scenario: New Scratch session
- **WHEN** Scratch's settings name Gemini Helium at high thinking and the owner starts a new session in Scratch
- **THEN** the model capsule shows Gemini Helium and high, and the bulb is lit

#### Scenario: New project session
- **WHEN** the owner starts a new session in a project folder that sets no model
- **THEN** it starts with the general default model and thinking level, and the bulb is off

#### Scenario: Switching model in Scratch
- **WHEN** the owner picks another model during a Scratch session and later starts a new Scratch session
- **THEN** the new session starts with Gemini Helium at high thinking again

#### Scenario: Persona model unavailable
- **WHEN** the model named in a folder's settings is not available
- **THEN** the session starts with a model Pi can use, and the owner sees a notice naming the missing model and the one in use

#### Scenario: Moved conversation
- **WHEN** a Scratch conversation is moved to a project
- **THEN** the copy keeps the model the conversation was using

### Requirement: Research in every Mac Studio session
The `knowledge_search` tool SHALL be available in every Mac Studio session, in any workspace, with the sources the daemon configuration allows. Its results SHALL be labelled as untrusted data in the tool's description. No session SHALL be restricted to read-only tools.

#### Scenario: Research from a project
- **WHEN** the owner asks a project session what a note says about a design choice
- **THEN** Pi can call `knowledge_search` and cite the result, in the same session that can edit code

#### Scenario: Web search switched off
- **WHEN** the daemon configuration disables web search
- **THEN** the tool does not offer a web source in any session

### Requirement: Confirm gate stays where it was
The confirm gate for tools on the owner's confirm list SHALL keep applying in Scratch sessions and SHALL NOT be added to project sessions.

#### Scenario: Send from Scratch
- **WHEN** Pi calls a tool on the confirm list from a Scratch session
- **THEN** the owner sees one native confirmation built from the real arguments, and denying it blocks the call

#### Scenario: Project session
- **WHEN** Pi calls a tool from a project session
- **THEN** it runs as it does in any Code session today, with no added confirmation

### Requirement: Briefings open in Scratch
Opening a "For you" briefing SHALL start a new session in Scratch and place the briefing's seed in the composer without sending it.

#### Scenario: Open a briefing from a project
- **WHEN** the owner taps a briefing while in a project session
- **THEN** the app switches to Scratch, starts a new session with Idea mode on, and the seed text is in the composer unsent

### Requirement: Pi offers to move a conversation to its project
In a Scratch session, when the conversation is clearly about one of the Mac's known projects, Pi SHALL be able to offer a move by drawing a move block naming that project. The block SHALL show the project and a single action. Nothing SHALL be moved until the owner taps it.

#### Scenario: Offer
- **WHEN** a Scratch conversation turns to changing the `reader` app and `reader` is a known project
- **THEN** Pi may draw a block offering "Continue in reader", with prose around it

#### Scenario: Unknown project
- **WHEN** a move block names a project that is not an available workspace
- **THEN** the block is read-only and says the project is unavailable

#### Scenario: Ignored offer
- **WHEN** the owner keeps typing without tapping the block
- **THEN** the conversation continues in Scratch and nothing is moved

### Requirement: Moving a conversation
The owner SHALL be able to move a Scratch conversation to a project from the move block or from "Move to project" in the session's overflow menu. Moving SHALL create a copy of the conversation in the project's workspace with its full history, open that copy, and keep the Idea mode state. The original SHALL remain in Scratch with a note naming where it continued. A move SHALL be refused while a turn is running.

#### Scenario: Move
- **WHEN** the owner taps "Continue in reader" on an idle Scratch conversation
- **THEN** the app opens a session in `reader` showing the same transcript, the header names `reader`, and the next turn runs with `reader` as its folder

#### Scenario: Original kept
- **WHEN** the move has completed and the owner opens the original from the Scratch group
- **THEN** it is intact and ends with a note that it continued in `reader`

#### Scenario: Busy
- **WHEN** the owner tries to move while Pi is replying
- **THEN** the app asks them to wait for the turn to finish and nothing is created

#### Scenario: Destination outside the project root
- **WHEN** a move request names a workspace that is hidden, unavailable or outside the configured project root
- **THEN** the daemon rejects it and creates nothing

#### Scenario: Failure
- **WHEN** the copy or the switch fails
- **THEN** the owner sees an error and stays in the working Scratch session
