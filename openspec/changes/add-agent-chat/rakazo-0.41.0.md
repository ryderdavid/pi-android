# Rakazo 0.41.0 calls used by the daemon

Recorded from the source in the published image (revision `a581d7f9c894f74652ae522080fdf0af654a5c8c`, build `20261223052205`) and checked against a disposable server (`pi-remote-daemon/contract/`). This is the connection Rakazo's own apps use. It is not a public API and may change with any release.

**Transport.** `POST /rpc/<group>/<call>` with body `{"json": <input>}` and answer `{"json": <output>}`; an error is `{"json": {"code", "status", "message"}}` with the same HTTP status. Headers: `Authorization: Bearer <signed session token>` and `x-rakazo-space-id`. No `Origin`: a bearer with the app's own origin would register the daemon as a phone. Streams answer `text/event-stream` with `data: {"json": <event>}` and a `heartbeat` event after 20 s of silence.

| Need | Call | Notes |
|---|---|---|
| Sign in | `POST /api/auth/sign-in/email` `{email, password}` | Needs an `Origin` Rakazo trusts (its web address), else 403. The `token` in the body is the signed bearer. Seven days, extended by use |
| Rejected session | any call | 401 `UNAUTHORIZED` |
| Version | `GET /internal/health` → `revision` | Loopback only, 404 through a proxy. `x-rakazo-build` on every RPC answer otherwise |
| Agent | `spaces/list`, `bots/list`, `bots/get {botId}` | `name`, `spaceId`, `threadId`, `unread`, `instructions` |
| Conversation | `threads/get {botId}` | `messages`, `olderCursor`, `cursor` (event position), `run`, `activeRuns`, `computer`. Live work is a message with id `progress:<run>` |
| Older messages | `threads/messages {botId, before}` | `before` is a message `seq`; `olderCursor` null at the start |
| Live events | `threads/subscribe {botId, cursor}` | Replays everything after `cursor`. Bot messages come without `payload.seq`, so read the snapshot again |
| Send | `threads/send {botId, text, clientNonce, expectedThreadId}` → `{seq}` | Same `clientNonce`: the first send's answer, no second message. Text also answers a pending question |
| Stop | `threads/stop {botId}` | Emits `run.cancelled`; the snapshot then shows neither the run nor that it was stopped |
| Answer | `threads/answer {botId, runId, messageId, answer, approvalEffectId?, expectedThreadId}` | 409 `CONFLICT` when answered, expired, or when `approvalEffectId` is not the pending one; nothing runs |
| Read | `threads/markRead {botId, displayedSeq}` | `displayedSeq` caps the advance |
| Waiting cards | `runs/list {filter: "active", status: "waiting_input"}` → `waitingMessageId`; `threads/messages {around: {messageId}}` | For a card older than the first page |
| Check-ins | `routines/list {botId}` | `active`, `nextRunAt` |
| Open work | `scratchpad/list {botId}` | `open` and `parked` items |
| Notes | `memory/list {botId}` | Markdown documents; a new agent has a `MEMORY.md` with only a heading |
| Files | `artifacts/listSpace {botId, madeByBots: true, limit: 60}` | |
| Approval mode | `autoReview/get {}` → `mode` | `ask`, `auto`, `never` |

**Cards.** A block `ask` with `approvalEffectId` is an approval (`allow`, `deny`, and often `always`); `outgoingDraft` carries a message to send. An `ask` with `actions` and no effect is a question; with neither it takes text. `input: "secret"` asks for a secret. `status` becomes `answered` with `answer`, and `expired` marks one nobody answered.
