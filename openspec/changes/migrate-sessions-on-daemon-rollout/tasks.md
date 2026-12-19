# Tasks

## 1. Handover protocol

- [x] 1.1 Idle detection per D2 (running, queued steer/follow-up, open PTY, 20 s quiet). Unit-test each condition and the prompt-just-sent race.
- [x] 1.2 `POST /api/v1/sessions/:id/handover` and `/abort` on the owning daemon per D3, with freeze, recheck, stop and restart-on-abort. Test frozen frames are queued and replayed exactly once.
- [ ] 1.3 Forward handover for relayed IDs to the previous daemon, with the existing PID/port check. Test a three-daemon chain.
- [ ] 1.4 Start a session on a given file with an explicit session ID (extends D7 of the drawer change). Test ID reuse is refused while the ID is live elsewhere.

## 2. Migration and retirement

- [x] 2.1 New daemon polls the previous listing and moves idle sessions one at a time per D1; retries busy ones. Test with fixture daemons: idle, busy-then-idle, terminal open, start failure.
- [x] 2.2 Close moved clients with 4009 and drop the session on the previous daemon. Test the client side receives 4009.
- [x] 2.3 Self-retirement per D5. Test a daemon never exits while it holds or relays a session.

## 3. Phone

- [x] 3.1 `RemoteTailscaleTransport` reconnects on 4009 to the same ID without an error notice and keeps the composer draft. Unit-test the close-code handling.

## 4. Rollout script and docs

- [ ] 4.1 `scripts/rollout.sh` per D6, with a dry-run mode. Test in an isolated agent dir and ports against fixture daemons.
- [x] 4.2 `--legacy` listing and approved retirement of pre-handover daemons per D7; never stops one with an attached client.
- [x] 4.3 Replace the hand-run rolling steps in `docs/pi-studio.md` with the script, including rollback.

## 5. Live verification

- [ ] 5.1 On the Mac: roll out with one idle and one replying session attached from the Fold8; confirm the idle one moves, the reply finishes, then that session moves; no notices on the phone.
- [ ] 5.2 Confirm retirement leaves one daemon listening, and report the legacy chain for owner approval.
- [ ] 5.3 Run daemon tests, `npm run check`, the four static guards, and `openspec validate migrate-sessions-on-daemon-rollout --strict`; report results.
