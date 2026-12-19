## MODIFIED Requirements

### Requirement: A2UI surfaces in Chat
Any session SHALL render an `a2ui` fence of A2UI v1.0 messages as native Compose components in the conversation, using only Pi theme tokens, whatever the session's workspace and whether or not Idea mode is on.
#### Scenario: Surface in an answer
- **WHEN** an answer contains an `a2ui` fence that creates a surface from the basic catalog and `pi.chat/v1`
- **THEN** the surface is drawn inline with Pi components and the prose around it renders unchanged
#### Scenario: Surface in a project session
- **WHEN** an answer in a project session contains an `a2ui` fence next to tool calls
- **THEN** the surface is drawn inline, its actions reach the agent, and the tool cards render unchanged
#### Scenario: Older client
- **WHEN** a client without A2UI support receives the same answer
- **THEN** the fence renders as a code block and no action frame is ever sent

### Requirement: Agent functions without a model turn
Agent functions SHALL be answered by read-only host handlers without starting a model turn or writing to the session, in every Mac Studio session.
#### Scenario: Search as you type
- **WHEN** the owner types into a person picker backed by an agent function
- **THEN** results update the surface's data model, no turn starts, and nothing is added to the session
#### Scenario: Undeclared function
- **WHEN** a surface calls a function name not declared in `pi.chat/v1` or not registered by the session's host
- **THEN** the call is refused with an error and no handler runs
#### Scenario: On-device session
- **WHEN** a surface in an on-device session calls an agent function
- **THEN** the picker shows the source as unavailable and no results are invented
#### Scenario: Slow source
- **WHEN** a handler takes several seconds to answer
- **THEN** the picker shows the Pi shimmer animation, older queries are cancelled as the owner types, and results appear when they arrive, with no retyping
#### Scenario: Failed source
- **WHEN** the source returns an error, the transport drops, or 60 seconds pass
- **THEN** the picker shows the source as unavailable with Retry, which reruns the same query, and no results are invented

### Requirement: One trustworthy confirmation for side effects
An action SHALL be input to the agent only. In a Scratch session, a tool on the confirm list SHALL run only after the owner approves a native confirmation built from that tool call's real arguments. In a project session, tools SHALL run as they do in any Code session, and a surface action SHALL still never count as consent.
#### Scenario: Sending from a surface
- **WHEN** the owner taps Send on a mail draft surface in a Scratch session and the agent calls the send tool
- **THEN** one confirm card shows the real recipient, subject and body, and the tool runs only if the owner approves
#### Scenario: Mislabelled button
- **WHEN** a surface button labelled "Save draft" in a Scratch session leads the agent to call a send tool
- **THEN** the confirm card shows that a message will be sent to the real recipient, and denying it blocks the call
#### Scenario: Read-only tools
- **WHEN** the agent calls `knowledge_search` or another tool not on the confirm list
- **THEN** no confirmation is shown
#### Scenario: Project session
- **WHEN** the owner taps a button on a surface in a project session and the agent then calls a tool
- **THEN** the tool call is the agent's own decision, shown as an ordinary tool card, with no confirm card
