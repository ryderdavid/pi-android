## 1. Prove the connection

- [ ] 1.1 Try the four points under "To settle first" against a throwaway Hermes home with a scripted model; record the calls in `hermes-1.0.6.md`. Stop if point 1 or 2 fails
- [ ] 1.2 Compare the findings with the contract draft of `add-agent-connectors` and change the contract where it fits only Rakazo

## 2. Package (in `~/Code/pi-studio-extensions`, after `add-agent-connectors`)

- [ ] 2.1 Create `packages/pi-agent-hermes`: ticket, connect, replay, conversation, send, stop, questions, approvals, interrupted work, version
- [ ] 2.2 Add the page rows and the instructions in `SOUL.md`
- [ ] 2.3 Add setup: profile, what Hermes asks about, removal
- [ ] 2.4 Add a fake Hermes and tests for every scenario; pass the conformance check
- [ ] 2.5 Add a contract run against a real throwaway Hermes that refuses the owner's own Hermes home

## 3. Verification

- [ ] 3.1 Check chat, page and switching both ways on the A35
- [ ] 3.2 Run all checks and CI in both repositories; run `openspec validate offer-hermes-agent --strict`
- [ ] 3.3 Document choosing Hermes, its limits and recovery in the package's README and `docs/pi-studio.md`
- [ ] 3.4 Install it for the owner only when he asks. His agent stays on Rakazo unless he switches it
