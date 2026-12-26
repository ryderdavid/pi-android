## Context

Read in the source of stock Hermes 1.0.6 on 2026-12-25, not yet tried against a running Hermes. Hermes offers two connections:

| | REST API server | Session WebSocket `hermes-gateway-v1` |
|---|---|---|
| Access | API key to store | one-use ticket from a socket only the same Mac user can open |
| Live events | per run | per conversation, with replay after a gap |
| Messages nobody asked for | must be polled for | arrive as events |
| Approval | by run | by exact prompt and run generation |
| Status | documented for other clients | documented for developers, may change with a release |

## Decisions

- **D1 The WebSocket, not REST.** It is the only one that delivers scheduled messages live and binds an approval to one prompt. The connector asks `gateway.sock` for a 30-second ticket on every connect, so its secret is empty.
- **D2 The conversation is the profile's "Bot Chat".** Hermes keeps exactly one per profile, compacts it instead of ending it, and can deliver scheduled work into it. Setup lists the profiles and recommends one just for the assistant, apart from coding work.
- **D3 Sending.** The message id becomes `submission_id`; Hermes admits an exact repeat once. If Hermes was interrupted mid-turn it marks the outcome unknown and holds what follows. The connector reports that work as interrupted and never repeats it. The owner's next message releases the hold.
- **D4 Approvals.** The contract's `allow` becomes `once`, sent with the prompt id and generation. Hermes does not say whether a command pays, so the connector reports `unknown` and offers no standing answer, and `session` and `always` are not passed on. Password, sudo and secret requests are named and answered in Hermes.
- **D5 Hermes asks about less than Rakazo.** Its approval covers dangerous commands and write tools of MCP servers marked `trust: untrusted`. A mail or calendar tool without that mark can act without asking. Setup shows the approval mode and lists connected servers without the mark, as a notice to confirm. It changes nothing in Hermes. The agent is also told to ask in words before sending, spending or deleting when Hermes will not ask, but that is guidance, not enforcement.
- **D6 Read state.** No conversation read mark was found in Hermes, so the connector leaves out `seen` and the daemon keeps the last position itself.
- **D7 Instructions are the profile's `SOUL.md`.** Written only if unchanged since it was read, in one step. A continuing chat keeps its old prompt, so the connector then runs `hermes sessions refresh-prompts --session` for the Bot Chat. Setup says that it edits this file; removing the agent takes the section out.
- **D8 The page.** From the profile's files, read-only: check-ins (`cron/jobs.json`), notes (`memories/`) and approval mode (`config.yaml`). It offers no `work`, `files`, `computer` or `clear`. A file in an unexpected shape makes only its own row unavailable.
- **D9 Versions.** The connector checks the capabilities it needs and reports any version other than the tested one as untested.

## Component inventory

Nothing visible is added or altered beyond what `add-agent-connectors` brings.

## Risks

- **The WebSocket can change with a Hermes release.** Only this package is affected. Its contract test runs a throwaway Hermes home with a scripted model and refuses to run on `~/.hermes`.
- **A gateway that is not running.** The connector says that Hermes cannot be reached and reconnects. It does not start Hermes.

## To settle first

Task 1.1 tries these against a throwaway Hermes. If the first or second fails, stop and return to the owner; the REST API is not a drop-in replacement.

1. A Node client can get a ticket, open the Bot Chat and see a scheduled message arrive live.
2. A repeated `submission_id` runs once, also after the gateway restarts.
3. The row order and ids stay stable when Hermes compacts the chat.
4. Refreshing the prompt makes a running Bot Chat use the cards.

The trial needs no Pi Studio code, so it can run before the contract is fixed. That is the better order: what it finds can still shape version 1.
