## 1. Prove the connection

- [ ] 1.1 Try the four points under "To settle first" against a throwaway Hermes home with a scripted model; record the calls in `hermes-1.0.6.md`. Stop if point 1 or 2 fails

## 2. Daemon

- [ ] 2.1 Move the shared types out of `rakazo.ts` and put Rakazo behind the service interface; the existing daemon and contract tests pass unchanged
- [ ] 2.2 Add `agent-service.json`, state per service, and `service` and `rows` in the view; test a rollback to the current daemon
- [ ] 2.3 Add `hermes.ts`: ticket, connect, replay, conversation, send, stop, questions, approvals, interrupted work, version
- [ ] 2.4 Add read marks, unprompted messages and the page rows for Hermes
- [ ] 2.5 Name the service in the card section; keep it in `SOUL.md` and refresh the ongoing chat
- [ ] 2.6 Extend `agent-setup.ts`: choice, profile, what Hermes asks about, switching back, `--remove`
- [ ] 2.7 Add a fake Hermes and tests for every daemon scenario, including secrets in answers and logs
- [ ] 2.8 Add a Hermes contract run that refuses the owner's own Hermes home

## 3. App

- [ ] 3.1 Keep drafts and unsent messages per agent, with the existing ones carried over
- [ ] 3.2 Name the service in all agent texts, in Chinese and English
- [ ] 3.3 Leave out rows and buttons the service does not have
- [ ] 3.4 Add unit and instrumented tests for each app scenario, including an older daemon

## 4. Verification

- [ ] 4.1 Compare the Hermes chat and page with the Rakazo ones on the A35, on the owner's theme, typeface and text size; run `node tools/check-ui-consistency.mjs`
- [ ] 4.2 Run the daemon, contract, protocol, translation, startup and Android checks and CI; run `openspec validate offer-hermes-agent --strict`
- [ ] 4.3 Update `docs/pi-studio.md`: choosing, switching, limits and recovery
- [ ] 4.4 Roll out the daemon and install on the Fold8 only when the owner asks. His agent stays on Rakazo unless he switches it
