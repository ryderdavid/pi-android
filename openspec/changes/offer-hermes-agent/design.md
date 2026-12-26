## Context

Read in the source on 2026-12-25, not yet tried against a running Hermes: stock Hermes 1.0.6 and Pi Studio at `39ac9344`.

Only `rakazo.ts` speaks Rakazo, and the phone already gets a reduced format. But `agent-link.ts` creates a `RakazoClient` itself and reads Rakazo's event names, the shared types live in `rakazo.ts`, and the card instructions and more than a dozen app texts name Rakazo.

Hermes offers two connections:

| | REST API server | Session WebSocket `hermes-gateway-v1` |
|---|---|---|
| Access | API key to store | one-use ticket from a socket only the same Mac user can open |
| Live events | per run | per conversation, with replay after a gap |
| Messages nobody asked for | must be polled for | arrive as events |
| Approval | by run | by exact prompt and run generation |
| Status | documented for other clients | documented for developers, may change with a release |

## Decisions

- **D1 One link, two services.** `AgentLink` keeps the connection loop, moods, attention and notes about stopped runs. It works against an interface (snapshot, older, follow, send, stop, answer, seen, page) and neutral events. Rakazo is moved behind it first, with its existing tests unchanged, before any Hermes code. Two separate links would duplicate the rules about when to notify.
- **D2 The WebSocket, not REST.** It is the only one that delivers scheduled messages live and binds an approval to one prompt. The daemon asks `gateway.sock` for a 30-second ticket on every connect, so nothing secret is stored.
- **D3 The conversation is the profile's "Bot Chat".** Hermes keeps exactly one per profile, compacts it instead of ending it, and can deliver scheduled work into it. Setup lists the profiles and recommends one just for the assistant, apart from coding work.
- **D4 Sending.** The phone's message id becomes `submission_id`; Hermes admits an exact repeat once. If Hermes was interrupted mid-turn it marks the outcome unknown and holds what follows. The chat then says the work was interrupted, and it is never repeated by itself. The owner's next message releases the hold.
- **D5 Approvals.** Only `once` and `deny` are used, with the prompt id and generation. `session` and `always` are never offered, and the daemon refuses them. Password, sudo and secret requests are named and answered in Hermes.
- **D6 Hermes asks about less than Rakazo.** Its approval covers dangerous commands and write tools of MCP servers marked `trust: untrusted`. A mail or calendar tool without that mark can act without asking. Setup shows the profile's approval mode, lists connected servers without the mark, and explains this before connecting. It changes nothing in Hermes. The card instructions tell the agent to ask in words before sending, spending or deleting when Hermes will not ask, but that is guidance, not enforcement.
- **D7 Read state.** No conversation read mark was found in Hermes, so the daemon keeps the last position seen, as it already does for stopped runs.
- **D8 Cards.** The marked section goes at the end of the profile's `SOUL.md`, with Hermes named in it. A continuing chat keeps its old prompt, so the daemon then runs `hermes sessions refresh-prompts --session` for the Bot Chat. The first 20,000 characters limit applies here too. Setup says that it edits this file; `--remove` takes the section out again.
- **D9 The page.** From the profile's files, read-only: check-ins (`cron/jobs.json`), notes (`memories/`), approval mode (`config.yaml`) and hours (`SOUL.md`). Open work, files and computer are not reported by the service, so the app leaves those rows out. A file in an unexpected shape makes only its own row unavailable.
- **D10 Settings.** The choice goes in a new `agent-service.json`; `agent.json` stays as it is, because older daemons read it strictly and must still work after a rollback. State files are kept per service.
- **D11 Drafts and unsent messages belong to an agent.** Today the phone keeps one list for whoever is connected, so after a switch a message queued for Rakazo would be sent to Hermes. They are stored per agent id. What exists at the update is assigned to the agent the phone last showed, and is held if that is unknown.
- **D12 Service in the view.** The view gains `service {id, name}` and `rows`. Without them the app assumes Rakazo and all rows, as today. For Hermes `openUrl` is empty, so there is no "Open in" button and unsupported content says to answer in Hermes on the Mac.
- **D13 Versions.** The daemon checks the capabilities it needs and names any version other than the tested one, as for Rakazo.

## Component inventory

| Element | Built from |
|---|---|
| Service name in existing texts | the same `Text`, `PageRow` and notice parts in `studio/agent/` |
| Rows a service does not have | `PageRow` left out; `PiDivider` only between groups that have rows |
| Work interrupted | the existing note line for stopped and failed runs |

No new component.

## Risks

- **The WebSocket can change with a Hermes release.** All of it stays in `hermes.ts`, with a contract test against a throwaway Hermes home and a scripted model. It must refuse to run on `~/.hermes`.
- **Editing `SOUL.md`** while the owner edits it: compare before writing, write atomically, and try later if it changed.
- **A gateway that is not running.** The daemon says that Hermes cannot be reached and reconnects. It does not start Hermes.

## To settle first

Task 1.1 tries these against a throwaway Hermes. If the first or second fails, stop and return to the owner; the REST API is not a drop-in replacement.

1. A Node client can get a ticket, open the Bot Chat and see a scheduled message arrive live.
2. A repeated `submission_id` runs once, also after the gateway restarts.
3. The row order and ids stay stable when Hermes compacts the chat.
4. Refreshing the prompt makes a running Bot Chat use the cards.
