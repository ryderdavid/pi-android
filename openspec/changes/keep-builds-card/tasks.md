# Tasks

- [x] 1.1 Mac: build number, last build and unfinished work, with tests
- [x] 1.2 App: card stays, folded when idle, unfinished section, with unit and emulator tests, English and Chinese
- [x] 1.3 Docs, and every scenario checked
- [ ] 2.1 Release after the owner's yes and sign-off

### Evidence (2026-12-28)

- Nothing waits: BuildsCardTest on an emulator (light, and dark at 340 dp with text at 1.3; pictures looked at), build-line.test
- An older Mac: BuildRulesTest (no `projects`)
- Commits or changed files; Landed; No chat: build-line.test (real worktrees, a cherry-picked commit), BuildsCardTest for the tap
- The number: build-line.test runs the real release script
- Read-only on the real project: 26 worktrees in 3.4 s on a busy Mac, in the background
- Not tried: the whole app against a real daemon
