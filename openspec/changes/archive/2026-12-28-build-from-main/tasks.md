# Tasks

## 1. Implementation

- [x] 1.1 Build line and build script: only the latest main, with tests
- [x] 1.2 Rollout: only the latest main, `--older`, empty daemons stop, with tests
- [x] 1.3 Sessions of the assistant: latest main, landing, honest result, with tests
- [x] 1.4 App: list of projects recovers, caption in the Builds card, with tests
- [x] 1.5 AGENTS.md and docs

## 2. Verification

- [x] 2.1 Check every scenario and record the evidence
- [x] 2.2 Release build 121 and the daemon from main (approved 2026-12-28), then sign-off

### Evidence (2026-12-28)

- Something on main is missing; Work that is not on main; Main goes on; The branch goes on: build-line.test (real repositories with a remote and a second clone; the real release script)
- Going back; Idle chats: rollout-fixture.test (real daemons from plists). A chat that is working after 90 seconds: not provoked; `retirable` is covered by rollout.test
- The local main is behind; Finished; Text from outside; What is left: coding-sessions.test (a scripted session lands on a bare remote)
- The first request fails; Opened again without a connection: StudioProjectsTest
- Caption in the Builds card: BuildsCardTest on an emulator
- 28 empty daemons stopped by hand first: live sessions went from 1.7 s to 0.12 s
- Known failure, also on main before this: `project names and pi-chat detection` expects a fixed set of folders on this Mac
