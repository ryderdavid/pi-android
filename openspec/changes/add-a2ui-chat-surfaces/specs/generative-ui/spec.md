## ADDED Requirements

### Requirement: A2UI surfaces in Chat
Chat SHALL render an `a2ui` fence of A2UI v1.0 messages as native Compose components in the conversation, using only Pi theme tokens.
#### Scenario: Surface in an answer
- **WHEN** an answer contains an `a2ui` fence that creates a surface from the basic catalog and `pi.chat/v1`
- **THEN** the surface is drawn inline with Pi components and the prose around it renders unchanged
#### Scenario: Older client
- **WHEN** a client without A2UI support receives the same answer
- **THEN** the fence renders as a code block and no action frame is ever sent

### Requirement: Progressive rendering and in-place updates
The renderer SHALL apply each complete message as it streams and SHALL update an existing surface by `surfaceId` without redrawing the conversation.
#### Scenario: Streaming surface
- **WHEN** a surface's components arrive over several streamed lines
- **THEN** defined components appear as they arrive, undefined ones show a skeleton, and the row never shrinks while streaming
#### Scenario: Live progress
- **WHEN** a later answer sends `updateDataModel` for a steps surface created earlier
- **THEN** the original surface updates in its original row and the later message draws nothing for it

### Requirement: Typed actions and receipts
User interaction SHALL reach the agent as a typed `a2ui.action` frame carrying only declared context. An answered input SHALL become a read-only receipt that persists in the session.
#### Scenario: Submitting a form
- **WHEN** the owner fills a form and taps its submit Button
- **THEN** one `a2ui.action` with the declared context is sent, the agent receives it as structured input, and the form collapses to a one-line receipt
#### Scenario: Reload
- **WHEN** the session is reopened on the same or another paired client
- **THEN** answered surfaces show their receipts and cannot be submitted again
#### Scenario: Offline
- **WHEN** the transport is disconnected
- **THEN** actions are disabled and nothing is queued

#### Scenario: Action while the agent is working
- **WHEN** the owner answers a surface while a turn is streaming
- **THEN** the action is queued as a follow-up, or as a steer when its component is declared steering, and it is not lost

### Requirement: Agent functions without a model turn
Agent functions SHALL be answered by read-only host handlers without starting a model turn or writing to the session.
#### Scenario: Search as you type
- **WHEN** the owner types into a person picker backed by an agent function
- **THEN** results update the surface's data model, no turn starts, and nothing is added to the session
#### Scenario: Undeclared function
- **WHEN** a surface calls a function name not declared in `pi.chat/v1` or not registered by the Chat extension
- **THEN** the call is refused with an error and no handler runs
#### Scenario: Slow source
- **WHEN** a handler does not answer within 3 seconds
- **THEN** the picker shows the source as unavailable without inventing results

### Requirement: On-device validation
Declarative `@checks` SHALL be evaluated on the device, and a Button with a failing check SHALL be disabled with its message shown.
#### Scenario: Invalid input
- **WHEN** a required field is empty or a value fails a check
- **THEN** the submit Button is disabled, the check message is shown, and no frame is sent

### Requirement: Closed catalog and safe failure
Only components in the declared catalogs SHALL render. Invalid content SHALL fail visibly and allow at most one automatic repair.
#### Scenario: Unknown component
- **WHEN** a surface references a component outside the catalogs or a malformed line arrives
- **THEN** the "Could not draw this" card appears with its source, one `a2ui.error` is sent, and a resent surface replaces the card
#### Scenario: Repeated failure
- **WHEN** the repaired surface also fails
- **THEN** the card remains and no further error is sent for that surface

### Requirement: Actions never act on their own
An action SHALL be input to the agent only. Side-effecting tools SHALL keep their own consent.
#### Scenario: Purchase confirmation surface
- **WHEN** the owner taps Confirm on a purchase or send surface
- **THEN** the agent receives the action, and any tool that would spend, send or delete still requires its own approval

### Requirement: No unrequested network access
Surfaces SHALL NOT fetch a URL unless the owner taps it or the exact URL came from a tool result in the session.
#### Scenario: Injected image URL
- **WHEN** a surface contains an Image whose URL did not appear in any tool result
- **THEN** only its host and a tap-to-load placeholder are shown, and no request is made
#### Scenario: Search thumbnail
- **WHEN** an Image uses a URL returned by `knowledge_search` earlier in the session
- **THEN** it loads automatically

### Requirement: Sandboxed canvas
Canvas content SHALL open only in the canvas pane or a full-height sheet, in an offline WebView, and SHALL report results only after the owner confirms.
#### Scenario: Network attempt
- **WHEN** a canvas document requests any network resource
- **THEN** the request is refused and the document keeps running
#### Scenario: Canvas result
- **WHEN** a canvas posts a result through the bridge
- **THEN** a native confirmation shows the payload, and only on approval is an `a2ui.action` sent

### Requirement: Pi-ui compatibility
Existing `pi-ui` fences SHALL keep rendering exactly as before while `a2ui` is introduced.
#### Scenario: Mixed history
- **WHEN** a session contains both `pi-ui` and `a2ui` fences
- **THEN** both render, and Gen blocks used as `pi.chat/v1` components look the same as their `pi-ui` versions
