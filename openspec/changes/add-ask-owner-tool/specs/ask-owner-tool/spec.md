## Purpose

Let Pi offer one chance to steer a material preference in the calling run, recover a live question on the phone and continue authorized work without depending on a reply or creating new approvals.

## ADDED Requirements

### Requirement: One answer in the calling run
When enabled and active, `ask_owner` SHALL be a model-only tool in on-device, Studio project and Studio Scratch sessions regardless of Idea bulb state. It SHALL return a result in the calling run, waiting only for an eligible question, without starting or enqueueing a chat turn. Completed results SHALL be ordinary read-only tool history.

#### Scenario: Decision during work
- **WHEN** an eligible call reaches a compatible host and attached phone with an available slot and no loop bypass
- **THEN** the owner sees one question and the calling tool waits until an answer or terminal non-answer
- **AND** the result goes to that tool call, not a new user message, `a2ui.action`, steer or follow-up

#### Scenario: Reopen an answered conversation
- **WHEN** the owner reopens a conversation or branch containing the tool call and its result
- **THEN** the localized read-only row distinguishes the original question and recommendation from the actual response or automatic continuation and its reason, without implying execution
- **AND** neither a result nor an interrupted call can submit an answer, change it or trigger an action

#### Scenario: Indirect call
- **WHEN** another tool or a codemode script tries to invoke `ask_owner` as a nested tool
- **THEN** it cannot open an owner question

### Requirement: Interrupt only for a material preference
Both Idea tiers, the shared tool guidance and overlapping catalog instructions SHALL distinguish optional visuals, one in-run preference and genuine consent. Pi SHALL inspect available evidence first, ask alone only if owner input would materially change the next step and a concrete in-scope course exists without further input, and avoid duplicate or substitute prompts. The tool SHALL allow at most one question per eligible SDK run.

#### Scenario: Useful visual but no blocker
- **WHEN** the owner requests a comparison, a plan to consider, a definition, a diff or routine implementation with a safe default
- **THEN** guidance favors an ordinary answer, appropriate optional `pi-ui` or `a2ui` content, or proceeding with the work, without a blocking question

#### Scenario: Repeated or simultaneous asks
- **WHEN** another valid non-loop call reaches the budget check after the run's slot was reserved, including after an answer, Cancel or automatic retry
- **THEN** the extra call returns `limited` immediately with its own recommendation continuation, without replacing the first wait or overriding the owner's answer or Cancel
- **AND** only a new eligible user start can rearm the slot; tool steps, queued steers, bulb changes and reconnect cannot

#### Scenario: No unsolicited interruption
- **WHEN** a non-goal custom start such as an idle A2UI action, or a call without an eligible start, reaches the budget check
- **THEN** it gets `limited` without a modal; guidance also respects plain/no-prompts requests and ignored-surface back-off without asking elsewhere

### Requirement: Goal and spec loops stay unattended
Pi SHALL NOT ask during an active goal or spec loop, between issues, or to re-confirm authorized work. In either runtime the executing SDK host SHALL probe `globalThis[Symbol.for("pi-goal-loop.active")]` locally on every valid execution, before checking UI support or run budget. Bypasses SHALL NOT open an owner question, start a timer, consume a slot, inject a message or terminate the run.

#### Scenario: Positive goal probe
- **WHEN** the callable returns exactly `true` in a Studio session child or device host, including on a user-message continuation, custom goal start or repeated call
- **THEN** the tool immediately returns `unavailable` with `reason:"goal_loop_active"` and the recommendation continuation, even without a compatible UI

#### Scenario: No goal extension or inactive goal
- **WHEN** the probe and goal extension are absent or the probe returns false on a normal user start
- **THEN** ordinary eligibility applies; neither host requires a loop installation, a remote flag or guessing from conversation text

#### Scenario: Uncertain loop signal
- **WHEN** the probe is broken, throws or returns a non-boolean, lookup fails, an extension goal command lacks a probe, or a custom goal start lacks a positive probe
- **THEN** the tool immediately returns `unavailable` with the recommendation continuation, no claimed active-loop reason and no exception or wait

#### Scenario: Work already scoped by the owner
- **WHEN** a goal authorizes work across ready issues, including any permitted commits, merges or pushes
- **THEN** guidance continues that work without a checkpoint or substitute question, respects narrower instructions such as local-only commits, and preserves the loop's actual verification, scope and stop rules

### Requirement: Bounded question contract
Every request SHALL require `kind` (one of `choice`, `confirm`, `rank`, `plan`, `input`), a plain-text `question` (1–320 Unicode code points) and a plain-text `recommendation` (1–240) stating what Pi will do if unanswered. Strings SHALL be nonblank. The tool SHALL validate before coercion, bypass or display and reject undeclared fields at every level.

#### Scenario: List and input fields
- **WHEN** a question includes items or an input hint
- **THEN** items require unique IDs matching `^[A-Za-z][A-Za-z0-9_-]{0,31}$`, labels (1–80) and optional detail (1–160); only steps allow an optional boolean `enabled` (default true)
- **AND** labels are not IDs; only input allows an optional placeholder (1–120)

#### Scenario: Recommendation is prose, not a response
- **WHEN** the course names an option, Yes or No, steps or a ranking, or describes an alternative not in the list
- **THEN** the text is valid without a matching ID; it neither preselects, reorders, toggles nor fills anything and cannot become a structured answer

#### Scenario: Invalid model input
- **WHEN** any kind lacks a recommendation, or receives a blank, non-string, control-containing or over-240-code-point recommendation, an invalid question, unknown kind, duplicate IDs, nine items, irrelevant fields, extra nested keys, default answer or timeout override
- **THEN** a field/limit error is returned without echoing the payload, opening UI, using a slot or inventing a continuation, including during a loop

### Requirement: Separate request, reply and outcome
Request (including recommendation), reply value and final outcome SHALL each fit 16 KiB of compact UTF-8 JSON, independently of envelopes, display copies and snapshot metadata. The host SHALL validate replies against the pending request. The client SHALL supply only an answered or override value, literal legacy text, or a separate Cancel; it SHALL NOT set continuation fields or reasons.

#### Scenario: Byte and character boundaries
- **WHEN** multibyte text, escaped characters and maximum-length lists are used
- **THEN** the implementations agree on code points and encoded sizes, accept valid limits without charging for repeated fallback text and reject overflow without clipping

#### Scenario: Invalid client input
- **WHEN** a reply has a wrong kind, unknown or repeated IDs, conflicting modes, extra keys, oversized data, copied recommendation, forged timeout or other host-only fields
- **THEN** the host returns `bad_args` without consuming the request or extending its deadline; a valid reply remains possible before expiry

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
`plan` SHALL present one to eight steps with reorder and enable controls and an optional note (1–512 code points). **Use this plan / 采用此计划** SHALL return `answered`, `decision:"approve"`, all ordered `steps` with IDs and enabled flags, and any note. Revise SHALL return `answered`, `decision:"revise"` and any note without steps. Neither action SHALL start execution.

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

### Requirement: Transparent carry-on
The tool SHALL return the original kind and one status. `timeout`, `unavailable` and `limited` SHALL be normal results with `proceedWithRecommendation:true`, the exact original `recommendation` and no answer fields. For those results Pi SHALL follow that course within existing authority and briefly note the reason and choice in its next normal response. Other statuses SHALL omit both continuation fields; only a positive goal bypass adds a reason code.

#### Scenario: No second wait or invented answer
- **WHEN** a preference cannot be shown or a further call is limited
- **THEN** Pi continues authorized work immediately, without claiming a reply, repeating the question, opening a card or adding a confirmation
- **AND** if the recommendation conflicts with an earlier answer or Cancel, that owner decision still governs

### Requirement: Host deadline and explicit cancellation
The host SHALL set one fixed **15-minute (900000 ms)** deadline when it opens a wait, including time queued or disconnected. It SHALL NOT restart on promotion, retry or reattachment. Only expiry without an accepted reply or Cancel SHALL yield `timeout`. An accepted Cancel SHALL stop dependent work.

#### Scenario: Owner answers instead
- **WHEN** a valid structured answer, literal input or override arrives before expiry
- **THEN** Pi uses that answer instead of the recommendation, even if it says No or requests revision; no timeout can later reverse it

#### Scenario: Back or Cancel
- **WHEN** the host accepts Cancel, including an actionable online Back or swipe dismissal
- **THEN** the result is `cancelled` with just kind and status; Pi stops dependent work without assuming Yes or No, re-asking, cancelling unrelated dialogs or blocking unrelated work

#### Scenario: Owner never returns
- **WHEN** the 15-minute deadline expires in the background or while disconnected
- **THEN** the live tool returns `timeout` with the recommendation continuation and no fabricated selection; Pi notes and follows that course within existing authority and the question is no longer actionable

#### Scenario: Stop or replace
- **WHEN** the run is aborted, the host resets its UI, or the local SDK session is replaced
- **THEN** the old request is withdrawn, any late reply is ignored and no successful result or timeout continuation is invented for an aborted run

#### Scenario: Host timer callback delayed
- **WHEN** a submission or cancellation reaches the host at or after the deadline before its timer callback runs
- **THEN** expiry wins exactly once and the late command receives `matched:false`, never a cancellation or successful submission

### Requirement: Mobile presentation and local lifetime
A supported phone SHALL show one EN/ZH sheet in dialog order with an app-owned heading identifying Pi as the author, full question, labeled full recommendation, 15-minute auto-continue note, remaining time and notice that answers enter the conversation. It SHALL distinguish questions from permissions and preserve edits across backgrounding and configuration changes while the engine and UI owner survive.

#### Scenario: UI temporarily absent
- **WHEN** a marked question is queued without a collector for over 30 seconds, the view detaches or a display timer runs out
- **THEN** neither the generic rescue path nor the UI sends Cancel; the live host decides expiry

#### Scenario: Maximum content and small screen
- **WHEN** a long recommendation accompanies eight options or steps at large font scale
- **THEN** the text wraps and scrolls without truncation, accessible controls and Cancel remain reachable above the keyboard, and the countdown is informational only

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
- **THEN** only the first valid submission before expiry can settle the wait; stale IDs return `matched:false`, no other question changes and a stale snapshot cannot reopen it

### Requirement: Preserve existing authority
Questions, answers, labels, plan decisions and continuations SHALL NOT dispatch an operation, confer authority, bypass a gate or create new confirmation requirements or stop rules. Work already authorized by the owner's request, active goal or repository rules SHALL proceed subject to actual instructions and existing policy. Out-of-scope effects remain out of scope. Model content SHALL render as inert data; the tool SHALL NOT solicit credentials or authentication codes.

#### Scenario: Misleading approval or automatic continuation before a gated tool
- **WHEN** a “Save draft” label, Yes, plan acceptance or any continuation precedes a direct or nested tool call matching Scratch's existing `PI_CHAT_CONFIRM` policy
- **THEN** the single existing `confirmGate` checks the actual call and arguments, and denial or no UI blocks that operation even during a goal

#### Scenario: Unlisted or already authorized work
- **WHEN** an authorized operation is not on Scratch's effective list, or a project or device session has no such gate
- **THEN** this feature adds no confirmation or blanket restriction and does not change any applicable SDK or platform check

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
- **THEN** its scrollable `params.message` (≤8 KiB UTF-8) includes the full question, recommendation, 15-minute auto-continue note, relevant ordered labels and instructions for a literal reply
- **AND** it can reply or cancel without JSON; no generic wire `timeout` or `timeoutMs` races host expiry

#### Scenario: Legacy text is not a protocol message
- **WHEN** an older client sends a valid string, even “Yes” or JSON resembling a plan approval
- **THEN** it becomes only input text or a structured kind's literal override; invalid or blank text gets `bad_args` without settlement, while an actual Cancel frame remains cancellation

#### Scenario: Unknown enhancement on a new phone
- **WHEN** a phone receives an unsupported question version
- **THEN** it offers literal input from readable fallback fields or a visible unsupported message with Cancel, not guessed structured controls

#### Scenario: Old host or headless adapter
- **WHEN** a valid execution lacks SDK UI, a callable input or a compatible adapter marker and has no positive goal signal
- **THEN** it returns `unavailable` immediately with the recommendation continuation and no active-loop reason, rather than probing with an ordinary input or waiting 15 minutes

#### Scenario: Absent or inactive tool
- **WHEN** a disabled, replaced or older extension or active tool list does not offer the tool
- **THEN** Pi does not fabricate a call, result or owner decision; it continues authorized work with a stated reasonable choice instead of waiting for the tool

#### Scenario: Mixed conversation
- **WHEN** history includes a `pi-ui` choice, an `a2ui` form, and a completed owner question
- **THEN** the first two retain their normal reply and action semantics and neither can resolve an owner question

### Requirement: Private aggregate measurement
Studio SHALL count only live `ask_owner` completions in authenticated, process-local `ideaMetrics.on` / `.off` buckets, preserving existing counters. Results SHALL limit details to kind, status and, only on positive goal bypass, `reason:"goal_loop_active"`. Metrics SHALL NOT use content, identifiers, timing, prompt scans or result-text parsing. Devices SHALL NOT export them.

#### Scenario: Completion source
- **WHEN** the Studio child emits an `evt` named `agent` with `data.type:"tool_execution_end"` and `data.toolName:"ask_owner"`
- **THEN** before replay, increment one `askOwner.byKind` and one `askOwner.byOutcome` using only `data.result.details` and `data.isError`

#### Scenario: Automatic outcomes and loop subset
- **WHEN** a timeout, headless skip, positive goal bypass and limited call finish in the same bucket
- **THEN** the outcome deltas are `timeout:1`, `unavailable:2`, `limited:1` and the kind counts increase by four in total
- **AND** `askOwner.goalLoopActive` increases by one as a subset of unavailable, not another outcome; no metric contains the recommendation

#### Scenario: Error or unknown details
- **WHEN** an end has `isError:true`, missing details, or unknown kind, status or reason
- **THEN** errors take outcome precedence; otherwise only answered, override, cancelled, timeout, unavailable and limited are recognized, with independent unknown buckets for kind and outcome
- **AND** only a non-error unavailable with the exact active-loop reason increments the subset; arbitrary reasons are ignored

#### Scenario: Count once
- **WHEN** a ranking, a No and a Revise finish with the bulb on and one cancellation finishes with it off, followed by replay and history refresh
- **THEN** on records three answered and off one cancelled; requests, replies, tool-result messages, snapshots and replay contribute no additional count or synthetic surface

#### Scenario: Bulb changes while waiting
- **WHEN** a question opens with the bulb off and finishes after it switches on
- **THEN** only the on bucket counts the completion, and an interrupted call without an observed completion adds no outcome

#### Scenario: Privacy and access
- **WHEN** sensitive text or an unexpected identifier appears in arguments or results
- **THEN** neither becomes a metric key or value, unknown values map only to fixed buckets, and unauthenticated callers cannot read the health report
