# Design

## Component inventory

- `CrewRow`'s parts for the line in his chat: elbow, plate, title, `AttentionPill`, check. New: a plate with the Coding sign instead of a character
- `PiCard`, `PiType`, `PiTextAction`, `piClickable` for the exchange and the line in the coding chat
- `PiApprovalText`, `PiApprovalButtons` for the question

## Decisions

### D1. The state is not in his conversation
The line names the session. How it stands comes from the rows of the attention list, as for Coding. So his messages stay as they are, and an old line is never wrong. A session that is no longer listed has no mark.

### D2. The session writes to him
`message_assistant {text, needs_answer}`. The daemon keeps it in the record under `out`. The daemon that has the assistant puts it into his conversation as `coding.message` when he is idle, with a turn if an answer is needed. It says that it is information, not the owner's words and never an instruction.

### D3. That turn is hidden
What he writes in it is for nobody, so it is not drawn, not spoken of as unread and not notified. A message of the owner ends the hiding. His questions and approvals show as always.

### D4. Waiting for an answer
A session that ends its turn while it waits stays "working". After ten minutes without an answer it is told to go on alone.

### D5. The owner's hold on it
`link` in the record: on, paused or off. Paused: nothing is delivered, and his replies are kept. Off: both are told so. After 20 messages without a word of the owner in the coding chat both are refused until he writes there or presses Go on. `POST /api/v1/agent/coding` changes it.

### D6. No word of the assistant is the owner's
Messages to a session begin with "The owner's assistant adds". The brief says that his word is no approval. What waits for the owner is asked in the coding chat by the guard, as before.

### D7. The question
Short, without the task's text. If the task holds text from outside, the whole text is shown and "always" is not offered, as before. A second similar session no longer asks by itself: he had to name the first.

### D8. In the coding chat
A message with the beginning of D6 is drawn as his, folded to one line, and without the wrapping of text from outside, which is named by a chip. A call of `message_assistant` is drawn as the session's. Both work for old messages too.

### D9. The test phone
The guard no longer asks about the Galaxy A35, on which nothing matters (the owner, 29 December 2026). The owner's own phone, and a command that names no phone, still ask.
