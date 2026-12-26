## 1. Contract

- [ ] 1.1 Write the contract (`docs/agent-connector.md`) with its schema in the daemon, covering D5 to D8
- [ ] 1.2 Add the example connector and `scripts/agent-connector-check.ts`

## 2. Daemon

- [ ] 2.1 Separate `agent-link.ts` from Rakazo inside the daemon first: same behaviour, existing tests pass
- [ ] 2.2 Add the connector host: process, reduced environment, limits, restart, field check, answer check
- [ ] 2.3 Add `agent-service.json`, settings per service, and `service` and `can` in the view; name the service in the card text
- [ ] 2.4 Extend the setup command: list, questions, pinned copy, `--update`, `--rollback`, switch, `--remove`
- [ ] 2.5 Add the rollout check
- [ ] 2.5a Pass on a standing answer only where D7 and D7a allow it; test payments, unknown, a card that did not offer it, and a changed card
- [ ] 2.6 Test every daemon scenario with the example connector, including crash, hang, oversized output and secrets in logs

## 3. Rakazo package (in `~/Code/pi-studio-extensions`)

- [ ] 3.1 Create `packages/pi-agent-rakazo` from `rakazo.ts`, its sign-in, fake server, tests and contract suite
- [ ] 3.2 Remove the Rakazo code from the daemon; the 30 agent tests and the 17 tests against a disposable Rakazo pass through the connector
- [ ] 3.3 Test moving over from today's files and back to the current daemon

## 4. App

- [ ] 4.1 Keep drafts and unsent messages per agent, with the existing ones carried over; show an uncertain message
- [ ] 4.2 Name the service in all agent texts, in Chinese and English; leave out what it cannot do
- [ ] 4.2a Add the standing answer to the approval card, with what it covers and where to remove it
- [ ] 4.3 Add unit and instrumented tests, including an older daemon

## 5. Verification

- [ ] 5.1 Compare the agent's chat and page before and after on the A35, on the owner's theme, typeface and text size; run `node tools/check-ui-consistency.mjs`
- [ ] 5.2 Run all checks and CI in both repositories; run `openspec validate add-agent-connectors --strict`
- [ ] 5.3 Update `docs/pi-studio.md`: connectors, setup, switching, writing one, recovery
- [ ] 5.3a When `add-agent-chat` is archived, drop its rule against standing answers, which this change replaces
- [ ] 5.4 Install the package, roll out the daemon and install on the Fold8 only when the owner asks
