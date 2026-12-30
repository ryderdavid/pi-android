# generative-ui Specification

## Purpose
Native, theme-consistent rendering of A2UI interactive surfaces inside Chat. It draws only declared-catalog components, validates input on the device, sandboxes offline canvas content, and delivers typed owner actions to the agent without authorizing side effects.

## Requirements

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
#### Scenario: Live surface off screen
- **WHEN** a surface is updating while it is scrolled out of view
- **THEN** a Live chip above the composer names it and its state, and tapping the chip scrolls to it

### Requirement: Typed actions and receipts
User interaction SHALL reach the agent as a typed `a2ui.action` frame carrying only declared context. An answered input SHALL become a read-only receipt that persists in the session.
#### Scenario: Submitting a form
- **WHEN** the owner fills a form and taps its submit Button
- **THEN** one `a2ui.action` with the declared context is sent, the agent receives it as structured input, and the form collapses to a one-line receipt
#### Scenario: Reload
- **WHEN** the session is reopened on the same or another paired client
- **THEN** answered surfaces show their receipts and cannot be submitted again
#### Scenario: Changing an answer
- **WHEN** the owner taps Change on a receipt and submits a new answer
- **THEN** a new action marked as superseding the earlier one is sent, and the earlier receipt shows as replaced
#### Scenario: Offline
- **WHEN** the transport is disconnected while the owner is filling a surface
- **THEN** Send is disabled with a "Waiting for connection" caption, everything entered is kept, and Send is enabled again on reconnect without anything being sent automatically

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
- **WHEN** a handler takes several seconds to answer
- **THEN** the picker shows the Pi shimmer animation, older queries are cancelled as the owner types, and results appear when they arrive, with no retyping
#### Scenario: Failed source
- **WHEN** the source returns an error, the transport drops, or 60 seconds pass
- **THEN** the picker shows the source as unavailable with Retry, which reruns the same query, and no results are invented

### Requirement: On-device validation
Declarative `@checks` SHALL be evaluated on the device, and a Button with a failing check SHALL be disabled with its message shown.
#### Scenario: Invalid input
- **WHEN** a required field is empty or a value fails a check
- **THEN** the submit Button is disabled, the check message is shown, and no frame is sent

### Requirement: Closed catalog and safe failure
Only components in the declared catalogs SHALL render. Invalid content SHALL fail visibly and allow up to two automatic repairs.
#### Scenario: Unknown component
- **WHEN** a surface references a component outside the catalogs or a malformed line arrives
- **THEN** the "Could not draw this" card appears with its source and a "Redrawing…" shimmer, an `a2ui.error` is sent, and a valid resent surface replaces the card
#### Scenario: Second repair
- **WHEN** the first repaired surface also fails
- **THEN** a second `a2ui.error` is sent and the agent may resend once more
#### Scenario: Repeated failure
- **WHEN** the second repaired surface also fails
- **THEN** the card remains with "Show source" and a manual "Try again", and no further automatic error is sent

### Requirement: One trustworthy confirmation for side effects
An action SHALL be input to the agent only. A tool on the confirm list SHALL run only after the owner approves a native confirmation built from that tool call's real arguments.
#### Scenario: Sending from a surface
- **WHEN** the owner taps Send on a mail draft surface and the agent calls the send tool
- **THEN** one confirm card shows the real recipient, subject and body, and the tool runs only if the owner approves
#### Scenario: Mislabelled button
- **WHEN** a surface button labelled "Save draft" leads the agent to call a send tool
- **THEN** the confirm card shows that a message will be sent to the real recipient, and denying it blocks the call
#### Scenario: Read-only tools
- **WHEN** the agent calls `knowledge_search` or another tool not on the confirm list
- **THEN** no confirmation is shown

### Requirement: No unrequested network access
Surfaces SHALL NOT fetch a URL unless the owner taps it or the exact URL came from a tool result in the session.
#### Scenario: Injected image URL
- **WHEN** a surface contains an Image whose URL did not appear in any tool result
- **THEN** only its host and a tap-to-load placeholder are shown, and no request is made
#### Scenario: Search thumbnail
- **WHEN** an Image uses a URL returned by `knowledge_search` earlier in the session
- **THEN** it loads automatically

### Requirement: Sandboxed canvas
Canvas content SHALL open only in the canvas pane or a full-height sheet, in an offline WebView. The first result an open canvas sends SHALL require the owner's confirmation.
#### Scenario: Network attempt
- **WHEN** a canvas document requests any network resource
- **THEN** the request is refused and the document keeps running
#### Scenario: First canvas result
- **WHEN** an open canvas submits a result through the bridge for the first time
- **THEN** a native sheet shows the exact payload, and only on approval is an `a2ui.action` sent
#### Scenario: Later results from the same canvas
- **WHEN** the same open canvas submits again after an approval
- **THEN** the action is sent without asking and leaves a receipt, and reopening the canvas asks again
#### Scenario: Display-only canvas
- **WHEN** a canvas never submits
- **THEN** the owner is never asked to confirm anything

### Requirement: Drag inputs keep the chat scrollable
Drag-based inputs SHALL start a drag only from a handle or a long-press, and SHALL leave a scroll gutter.
#### Scenario: Scrolling past a reorder list
- **WHEN** the owner swipes vertically on a reorder list or a 2x2 board anywhere except a grip handle or a long-pressed point
- **THEN** the chat scrolls and no item moves
#### Scenario: Accessible alternative
- **WHEN** TalkBack is on
- **THEN** the same moves are available through arrow buttons

### Requirement: Pi-ui compatibility
Existing `pi-ui` fences SHALL keep rendering exactly as before while `a2ui` is introduced.
#### Scenario: Mixed history
- **WHEN** a session contains both `pi-ui` and `a2ui` fences
- **THEN** both render, and Gen blocks used as `pi.chat/v1` components look the same as their `pi-ui` versions

### Requirement: Shortlist component
The catalog SHALL include a `Shortlist` that filters its items against a numeric limit on the device, without a model turn.
#### Scenario: Dragging the limit
- **WHEN** the owner drags the limit below an item's amount
- **THEN** the item is dimmed at once and says how far over it is, and no message is sent
#### Scenario: Choosing
- **WHEN** the owner selects an item and submits
- **THEN** one `shortlist.submit` action carries the item id and the limit

### Requirement: Sign-off card
The app SHALL draw a checklist on which each item can be marked as working or as a problem, with a note for a problem. The button SHALL say what sending will do with the current marks. Items without a mark MUST be sent as waiting, never as working or as problems.

#### Scenario: Mixed answers
- **WHEN** the owner marks three items as working and one as a problem with a note
- **THEN** the button says that three are closed and one is fixed, and sending delivers the marks and the note

#### Scenario: Leaving to try something
- **WHEN** the owner marks two items, uses another app and comes back, also after Android ended the app
- **THEN** both marks and any note are still there

#### Scenario: Nothing marked
- **WHEN** no item is marked
- **THEN** the card can't be sent

#### Scenario: Already sent
- **WHEN** the card was sent
- **THEN** it shows what was answered and can't be sent again

#### Scenario: Large text and TalkBack
- **WHEN** the text size is at its largest or TalkBack is on
- **THEN** every label can be read in full, and each mark names its item and its state

### Requirement: Yes or no card
The app SHALL draw a single-pick choice block whose only options are Yes and No as a card in the conversation with the whole question and both buttons side by side, and one tap SHALL send that answer as the owner's message.

#### Scenario: One tap
- **WHEN** the owner taps Yes
- **THEN** "Yes" is sent once as an ordinary message and the card shows that answer

#### Scenario: Answered another way
- **WHEN** the owner types or says something else instead
- **THEN** the card locks

#### Scenario: Reopened chat
- **WHEN** a chat with an answered card is opened again
- **THEN** the card still shows its answer and cannot send

#### Scenario: Other choices
- **WHEN** a choice has other options, details or allows several picks
- **THEN** it keeps its rows and Send button

### Requirement: A choice card remembers its answer
After the owner sent a choice, the card SHALL show what he picked and be locked, also when its row is made again and when the conversation is opened again.

#### Scenario: Scrolled away and back
- **WHEN** the owner sends the first of three options, scrolls away and comes back
- **THEN** the first is marked, the others are not, and nothing can be sent again

#### Scenario: He wrote something else
- **WHEN** his next message names none of the options
- **THEN** the card stays open

### Requirement: Pictures in the assistant's cards load by themselves
In the assistant's chat and in his specialists' conversations, a picture SHALL load without a tap when a web tool returned its exact address in that conversation. The Mac SHALL fetch it for the phone.

#### Scenario: Photos from a shop
- **WHEN** a card shows a photo whose address the assistant took from a shop's page
- **THEN** it loads at once, also after the app was restarted, and the shop sees the Mac and not the phone

#### Scenario: A picture from a mail
- **WHEN** the address stood in a mail that was read in the conversation
- **THEN** no request is made until the owner taps it

#### Scenario: An address that no tool returned
- **WHEN** a card holds an address that the assistant wrote himself
- **THEN** no request is made until the owner taps it

#### Scenario: It does not come
- **WHEN** a picture cannot be fetched
- **THEN** its place keeps its size and says so, and a tap tries again
