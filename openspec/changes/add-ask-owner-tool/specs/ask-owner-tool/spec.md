## Purpose

Let Pi pause a running task for one decision only the owner can supply, collect it on the phone, and continue the same task without granting permissions or losing a live question on reconnect.

## ADDED Requirements

### Requirement: One answer in the calling run
When enabled, `ask_owner` SHALL be a model-facing interactive tool in on-device, Studio project and Studio Scratch sessions regardless of Idea bulb state. It SHALL wait for one result in the calling run, not start or enqueue a chat turn. Completed results SHALL be ordinary read-only tool history.

#### Scenario: Decision during work
- **WHEN** Pi calls `ask_owner` to resolve an ambiguity before the next step
- **THEN** the owner sees one question and the calling tool waits until an answer or terminal non-answer
- **AND** the result goes to that tool call, not a new user message, `a2ui.action`, steer or follow-up

#### Scenario: Reopen an answered conversation
- **WHEN** the owner reopens a conversation or branch containing the tool call and its result
- **THEN** the recorded outcome is readable and cannot be submitted again or changed into a new action

#### Scenario: Indirect call
- **WHEN** another tool or a codemode script tries to invoke `ask_owner` as a nested tool
- **THEN** it cannot open an owner question

### Requirement: Interrupt only for a blocker
Both prompt tiers SHALL reserve the tool for material decisions that cannot be resolved from instructions, available evidence or a safe reversible default. The system SHALL allow at most one question per user-initiated run, including retries and intermediate tool steps, and SHALL NOT solicit the same decision through another surface.

#### Scenario: Useful visual but no blocker
- **WHEN** the owner requests a comparison, a plan to consider, a definition, a diff or routine implementation with a safe default
- **THEN** guidance favors an ordinary answer, appropriate optional `pi-ui` or `a2ui` content, or proceeding with the work, without a blocking question

#### Scenario: Repeated or simultaneous asks
- **WHEN** two calls compete, a later step asks again after cancellation, or automatic retry attempts another question for the same run
- **THEN** at most one prompt opens, extra calls return `limited` without waiting, and the next independent user run can ask again

#### Scenario: Goal loop active
- **WHEN** an active goal loop is detected via `globalThis[Symbol.for("pi-goal-loop.active")]()`
- **THEN** `ask_owner` returns immediately with `status: unavailable`, `reason: goal_loop_active`, `proceedWithRecommendation: true` and the original `recommendation` without opening a modal, waiting, or stalling the loop

#### Scenario: No unsolicited interruption
- **WHEN** a custom action starts a run without a fresh owner prompt or the owner has requested plain text and no prompts
- **THEN** custom-only runs cannot open a question and the guidance respects the owner's request rather than replacing ignored surfaces with a modal

### Requirement: Bounded question contract
The tool SHALL accept a nonblank plain-text `question`, a nonblank plain-text `recommendation` stating what Pi will do if unanswered, and one of `choice`, `confirm`, `rank`, `plan` or `input`, with only that kind's declared fields. It SHALL reject invalid requests before showing UI and validate replies against the original request. Display labels SHALL NOT be used as identifiers.

#### Scenario: Invalid model input
- **WHEN** arguments contain an unknown kind, a blank question, a missing or blank recommendation, duplicate item IDs, nine ranked items, an irrelevant field or a supplied callback or permission flag
- **THEN** the call reports invalid arguments without showing a partial question or sending any action

#### Scenario: Invalid client input
- **WHEN** a structured reply has the wrong kind, an unknown ID, repeated IDs, conflicting response modes or an oversized value
- **THEN** the host rejects it without consuming the pending question or manufacturing an answer, and a valid submission remains possible before expiry

### Requirement: Choice by identifier
`choice` SHALL offer two to eight options. It SHALL require one selection by default, or one or more distinct selections when `multi` is true. Explicit submission SHALL return `status: answered` and `ids` in option order.

#### Scenario: One alternative
- **WHEN** the owner chooses the second of two storage options and submits
- **THEN** only its stable ID is returned even if the option labels are translated

#### Scenario: Multiple alternatives
- **WHEN** the owner selects C then A from A, B, C in a multi-choice question
- **THEN** submission returns A and C in that order, and clearing all choices disables submission

### Requirement: Preference confirmation
`confirm` SHALL offer an explicit Yes and No for a preference, with no preselected response. It SHALL return an answered boolean `confirmed` and SHALL NOT present a permission grant.

#### Scenario: Negative answer
- **WHEN** the owner answers No to keeping a compatibility alias
- **THEN** the result is `answered` with `confirmed: false`, not cancellation

#### Scenario: Affirmative answer
- **WHEN** the owner answers Yes
- **THEN** the result is `answered` with `confirmed: true` for this preference alone

### Requirement: Complete ranking
`rank` SHALL accept two to eight items and return `answered` with `order` containing every original ID exactly once, highest priority first. Moving items SHALL NOT submit them.

#### Scenario: Accessible reorder
- **WHEN** the owner moves the last item to first using the grip or accessible arrow controls and submits
- **THEN** the returned order matches the visible order, and scrolling outside a grip does not reorder items

#### Scenario: Incomplete order
- **WHEN** a client omits an item from the order
- **THEN** the reply is refused rather than silently filling in the missing item

### Requirement: Plan feedback
`plan` SHALL present one to eight steps with reorder and enable controls, an optional note and a primary **Use this plan / 采用此计划** action. Accepting the plan SHALL return `answered`, `decision: approve`, the complete ordered `steps` with IDs and enabled flags, and the note if provided. Requesting changes SHALL return `decision: revise` and an optional note without approval.

#### Scenario: Adjust a plan
- **WHEN** the owner reorders two steps, disables one, adds a note and accepts
- **THEN** all steps including the disabled one are returned in the edited order with the note, and the interaction itself executes nothing

#### Scenario: Request changes
- **WHEN** the owner disables every step
- **THEN** acceptance is disabled but Revise remains available and returns feedback without approving any steps

### Requirement: Input and free-text alternative
`input` SHALL collect a nonblank text answer. Every structured kind SHALL also offer a free-text alternative instead of a forced selection. An override SHALL return only `status: override`, the original kind and `text`, without implicit selections or approval. No path SHALL submit the chat composer's draft.

#### Scenario: Direct input
- **WHEN** the owner submits a project name in an `input` question
- **THEN** the result is `answered` with the entered `text`, not a command, structured selection or ordinary chat message

#### Scenario: None of the above
- **WHEN** the owner selects an option, switches to answering in their own words and submits a different approach
- **THEN** only the override is returned, even if it looks like JSON, a slash command or an affirmative answer

#### Scenario: Blank or excessive text
- **WHEN** the input or override is whitespace only or exceeds 2,048 Unicode code points
- **THEN** submission is disabled with a localized explanation and no value is silently truncated

### Requirement: Cancellation, bounded waits, and timeout recommendation
The owner SHALL be able to cancel without answering. A live question SHALL expire on a fixed 15-minute host-controlled deadline that does not restart on reattachment. Explicit cancellation, abort and replacement SHALL NOT select a default, imply refusal or approval, or automatically re-ask. Expiry with no reply SHALL return `status: timeout` with `proceedWithRecommendation: true` and the original `recommendation` so Pi can carry on with its stated recommendation for non-consequential work, without implying consent for gated side effects.

#### Scenario: Back or Cancel
- **WHEN** the owner explicitly cancels or dismisses an online question with Back
- **THEN** the tool returns `cancelled` without answer or recommendation-continuation fields, releases the wait and does not cancel unrelated dialogs

#### Scenario: Owner never returns
- **WHEN** the 15-minute deadline expires in the background or while disconnected
- **THEN** the live tool returns `timeout` with `proceedWithRecommendation: true` and the original `recommendation`, no actionable question remains on reconnect, and Pi may carry on with that recommendation within existing authority while transparently noting it

#### Scenario: Stop or replace
- **WHEN** the run is aborted, the host resets its UI, or the local SDK session is replaced
- **THEN** the old request is withdrawn, any late reply is ignored and no successful result or timeout continuation is invented for an aborted run

### Requirement: Mobile presentation and local lifetime
A supported phone SHALL show the current session's live questions in the existing single-dialog order with the required recommendation, a note that Pi will carry on with it after 15 minutes if unanswered, localized English and Chinese controls, accessible labels, reachable actions above the keyboard and a clear distinction from permission prompts. A live question and its in-memory edits SHALL survive backgrounding and configuration changes while the same engine and UI owner survive.

#### Scenario: Another dialog is active
- **WHEN** a question arrives behind a normal extension dialog
- **THEN** it waits its turn without obscuring that dialog, and a stale tap on either dialog cannot answer the other

#### Scenario: Return to the local app
- **WHEN** the owner backgrounds the app while editing, changes screen configuration and returns before expiry with the same local host
- **THEN** the same question and unsent edits remain, no response has been sent, and the owner can still answer or cancel

#### Scenario: Local host was killed
- **WHEN** Android starts a new host and restores a file containing a call without a live waiter
- **THEN** no editable question or draft is reconstructed from the transcript, and no answer is replayed

### Requirement: Studio recovery without resubmission
The live Studio host SHALL retain a pending question across socket loss, backgrounding and switching away from the conversation. Restoring the same live session SHALL recover at most one current question, including after replay loss. Offline or replaying clients SHALL retain available edits, show connection state and send neither answers nor cancellations automatically.

#### Scenario: Short disconnect
- **WHEN** the socket drops while the owner edits a ranking and later catches up in the same app
- **THEN** sending is disabled until the connection is live and reconciled, the edits remain for the same request, and only a new explicit submission sends them

#### Scenario: Replay expired or phone process restarted
- **WHEN** replay no longer covers the request or a fresh phone process resumes the same running Studio session
- **THEN** the live snapshot restores the question with the original identity and deadline even without the original request frame, not unsent text lost with the old process

#### Scenario: Switch or roll out while waiting
- **WHEN** the owner switches to another Studio conversation or a new daemon release appears while the tool waits
- **THEN** the original run stays busy on its host, does not move or auto-cancel, and its pending question is shown only on return to that conversation

#### Scenario: Waiter gone
- **WHEN** another attached client answered, the host ended or the recovered live state has no matching pending request
- **THEN** the old sheet is no longer actionable and neither a replayed request nor a saved conversation can reopen it

### Requirement: Single settlement under races
Only the current pending request in its originating live session SHALL accept an answer or cancellation. Retries, replay, duplicate taps and uncertain delivery SHALL NOT produce a second result or an unverified success indication.

#### Scenario: Lost acknowledgement after delivery
- **WHEN** the phone loses the connection just after sending and the host accepted the answer
- **THEN** reconciliation removes the question without retransmission or a second tool result

#### Scenario: Lost before delivery
- **WHEN** an answer did not reach the host and reconciliation still shows the same live request
- **THEN** the owner can explicitly retry with retained edits; reconnect alone sends nothing

#### Scenario: Wrong request or expired reply
- **WHEN** two submissions race, a stale snapshot follows settlement or a phone sends an answer for a different or expired request
- **THEN** only the first matching live submission can settle the wait and no other question is changed

### Requirement: Answers never confer authority or block authorized work
A question, answer, button label, plan acceptance or continuation (`proceedWithRecommendation: true`) SHALL NOT authorize, dispatch or bypass consent for an existing gated high-risk side effect, and SHALL NOT add new confirmation gates or stop rules to work already authorized by the owner's prompt, active goal or repository rules. Model-provided content SHALL render as inert data and the tool SHALL NOT solicit credentials or authentication codes.

#### Scenario: Misleading approval or timeout before a gated tool
- **WHEN** a Scratch answer labeled “Save draft”, a Yes, or a timeout continuation is followed by a confirm-listed send tool call
- **THEN** the existing independent confirmation shows the actual tool arguments, and denial or lack of consent prevents the send

#### Scenario: Project or on-device plan
- **WHEN** a plan mentions deployment, deletion, spending or a handoff and the owner accepts the plan
- **THEN** no operation, permission grant, trust change or handoff is triggered by that response; no required separate authorization is satisfied and no blanket project gate is added

#### Scenario: Injected instructions
- **WHEN** text contains markup, an action name, a URL or a request to enter a password
- **THEN** the UI executes nothing, fetches nothing, identifies the question as model-authored and lets the owner decline without supplying a secret

### Requirement: Compatible degradation
Unsupported or disabled configurations SHALL remain usable without waiting on an unknown interaction. Missing support SHALL NOT be mistaken for an owner answer. Ordinary extension dialogs, `pi-ui` replies and `a2ui` actions and receipts SHALL keep their existing behavior.

#### Scenario: Old phone with a new host
- **WHEN** the phone understands ordinary text input but ignores the structured enhancement
- **THEN** it can answer the plain question or cancel within the same bounded wait; a text answer to a structured question is only an override

#### Scenario: Legacy text is not a protocol message
- **WHEN** an older client submits a string that looks like a structured approval or sends an empty answer
- **THEN** the first is treated as literal text only and the second as cancellation, never as approval

#### Scenario: Old host, headless execution, goal loop or disabled tool
- **WHEN** the tool is absent, disabled, running inside an active goal loop, or cannot reach a compatible host UI
- **THEN** it is not offered or returns `unavailable` promptly with `proceedWithRecommendation: true` and the original `recommendation` (adding `reason: goal_loop_active` when bypassed for a goal loop), allowing Pi to proceed with non-gated work and note the choice transparently instead of stalling or triggering another modal

#### Scenario: Mixed conversation
- **WHEN** history includes a `pi-ui` choice, an `a2ui` form, and a completed owner question
- **THEN** the first two retain their normal reply and action semantics and neither can resolve an owner question

### Requirement: Private aggregate measurement
Studio SHALL expose only bounded, process-local `askOwner` counts by known kind and outcome under the existing authenticated `ideaMetrics` on/off buckets. Counting SHALL NOT alter existing metrics, include user content or identifiers, or count replay, snapshots or subsequent receipt rendering. On-device sessions SHALL NOT export these data.

#### Scenario: Count once
- **WHEN** one ranked answer finishes with the bulb on and one cancellation finishes with it off, followed by a reconnect and history refresh
- **THEN** the corresponding buckets count each completion once, with no synthetic A2UI surface, error or extra assistant message counted for the question

#### Scenario: Bulb changes while waiting
- **WHEN** a question opens with the bulb off and finishes after it switches on
- **THEN** only the on bucket counts the completion, and an interrupted call without an observed completion adds no outcome

#### Scenario: Privacy and access
- **WHEN** sensitive text or an unexpected identifier appears in arguments or results
- **THEN** neither becomes a metric key or value, unknown values map only to fixed buckets, and unauthenticated callers cannot read the health report
