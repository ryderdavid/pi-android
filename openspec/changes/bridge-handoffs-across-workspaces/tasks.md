# Tasks

## 1. Planning home and baseline

- [x] 1.1 With the owner's approval, move this change directory to `~/Code/pi-android/openspec/changes/` (move, not copy) and verify `openspec validate bridge-handoffs-across-workspaces --strict` passes there and the directory no longer exists here
- [x] 1.2 Run `npm run check` and `npm test` in `pi-remote-daemon` and the `app/src/test/kotlin/app/pi/studio` unit tests before any edit; record the baseline results in the change's `design.md`
- [x] 1.3 Read `switchStudio`/`switchStudioAwait` and record in `design.md` whether switching deletes the previous daemon session; if it does, add a task in group 5 to keep it and verify with a unit test

## 2. Daemon: continue intent

- [x] 2.1 Add the strict `continue_change` request schema beside the existing one and verify with tests that each schema rejects the other's shape and that the existing `handoff.test.ts` and `promotion.test.ts` pass unmodified (spec: New-change flow is preserved, Older client)
- [x] 2.2 Implement source checks by ownership and idleness with distinct statuses; verify with tests for a Code source, a Chat source, a busy source, an unknown ID and an ID owned by a fake previous listener (spec: Any owned session can be a source)
- [x] 2.3 Implement destination and change resolution through `workspace()` plus the strict OpenSpec status check; verify with tests for hidden names, a symlink escaping the root, a missing change and empty CLI output (spec: Wrong workspace, Continue names a missing change)
- [x] 2.4 Implement the read-only continue preview and verify with a temp-repository test that asserts the acceptance fields and an identical repository and board snapshot afterwards (spec: Acceptance preview from Chat, Preview writes nothing)
- [x] 2.5 Implement idempotent confirmation with the freshness recheck and a per-workspace reservation queue; verify with tests for stale, expired, repeated and concurrent double confirmation, and for two pending handoffs into one workspace (spec: Stale preview, Expired preview, Connection lost during confirmation, Double tap, Same project)
- [x] 2.6 Add the non-mutation snapshot assertion (tree, refs, status, board listing) around a full continue flow and verify it passes (spec: Unchanged after continue)
- [x] 2.7 Return the distinct collision status from the new-change path and verify with a test that creates the change first (spec: Creation collides with an existing change)
- [x] 2.8 Add `capabilities.handoff` to health and a read-only `control/changes` listing for a workspace; verify with tests, including that a build without the continue route answers a continue request with a rejection and an unchanged fixture (spec: Continue sent to a host that cannot do it)
- [x] 2.9 Update the Start in Code section of `docs/pi-studio.md` for both intents, the statuses and the retry behavior; verify the documented test commands run

## 3. Android: contract and state

- [x] 3.1 Extend `StudioControl`/`StudioControlJson` with capabilities, change listing, continue preview and confirm parsing; verify with unit tests for valid, truncated and unknown-field payloads
- [x] 3.2 Map the new statuses to distinct failures and bilingual messages; verify with unit tests per status including "already exists" carrying the change name
- [x] 3.3 Build the draft packet from preview fields with the same wording as the portable package; verify with a unit test against a shared golden text

## 4. Android: presentation

- [x] 4.1 Add the Continue mode to the handoff sheet (project picker, change list with progress, preview with warnings and "creates nothing") and verify with state-holder unit tests for selection, back, expiry and busy
- [x] 4.2 Add the Code entry point and relax the source rule to any Studio session for continue only; verify with unit tests that new-change mode still requires Chat (spec: Code session as source)
- [x] 4.3 Gate the Continue mode on advertised capability and show the limitation with a "Copy note" action otherwise; verify with a unit test using a health payload without capabilities (spec: Older host)
- [x] 4.4 Guard confirm against double taps and repeat the same nonce after a transport failure; verify with a fake API that drops the first response (spec: Double tap, Connection lost during confirmation)

## 5. Android: opening

- [x] 5.1 After confirmation, warn about terminals, switch to the destination, attach to the reserved session and set the draft; verify with a unit test that no prompt is sent (spec: Draft awaits the owner)
- [x] 5.2 Report "prepared but not opened" with the destination name when attach fails; verify with a fake that fails the switch (spec: Switch fails after preparation)
- [x] 5.3 Verify with a unit test that the source session remains in the session list after a same-project handoff (spec: Original remains)

## 6. Integration

- [ ] 6.1 Run a full continue flow against an isolated daemon on a loopback port with its own session and knowledge roots and a fixture copy of `redesign-sessions-bottom-dock`, from a Chat source and from a Code source; verify the acceptance fields and the unchanged snapshot
- [ ] 6.2 Run the existing new-change flow against the same isolated daemon and verify the worktree, documents and tasks match the pre-change behavior

## Workflow follow-up

- Rolling the daemon out to the production service, and building, signing or installing an Android build, each need separate owner approval and follow `docs/pi-studio.md`.
