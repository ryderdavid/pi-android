## 1. Implementation

- [x] 1.1 Create a separate worktree from current origin/main (93f15fae)
- [x] 1.2 Record the Rakazo 0.41.0 calls needed for sign-in, history, sending, live events, stopping, questions, approvals, read state and page data
- [x] 1.3 Add synthetic fixtures for those calls with no personal data
- [x] 1.4 Add the daemon agent settings, owner-only session storage and a sign-in setup command
- [x] 1.5 Build the isolated Rakazo module with reconnect, ordering, duplicate protection and version checks
- [x] 1.6 Add authenticated daemon routes and a live stream for the conversation, answers, page data and artwork
- [x] 1.7 Feed agent events and read state into the existing attention list
- [x] 1.8 Test the daemon for restarts, lost connections, expired sign-in, duplicate sends, stale approvals and credential leaks
- [x] 1.9 Add phone models and a client for the agent routes, including behavior with an older daemon
- [x] 1.10 Add the pinned agent entry to Sessions with its unread state
- [x] 1.11 Build the agent chat header, messages, choices, approvals and message box with existing theme tokens
- [x] 1.12 Add the spritesheet player with state poses, exact pixel sizing, reduced motion and neutral fallback
- [x] 1.13 Register artwork caches with PiMemoryTrimmer and keep artwork loading out of cold start
- [x] 1.14 Build the agent page and its fold and unfold layouts
- [x] 1.15 Add offline sending, draft retention and reading position restore
- [x] 1.16 Add Chinese and English text for every new string
- [x] 1.17 Add unit and UI tests for each requirement
- [x] 1.18 Add a contract suite that runs against a disposable real Rakazo server and can later gate updates
- [x] 1.19 Run the daemon, protocol, startup, translation and Android safety checks
- [x] 1.20 Check the cover, unfolded, keyboard, light, dark and reduced-motion layouts on the Galaxy A35 test phone against the board (deferred by the owner on 2026-12-24; done on an emulator with the A35's screen, see evidence.md) Done on the A35 on 27 December 2026: all 25 agent checks pass and the pictures were compared.
- [x] 1.21 Confirm that the repository and built app contain no character artwork, credentials or personal content
- [x] 1.22 Update the Pi Studio documentation with setup, limits and recovery steps

## 2. Verification

- [x] 2.1 Check every scenario in specs/ and record the evidence, then run openspec validate add-agent-chat --strict.

## Execution tracking

Use bd for epic pia-9co. Review pia-9co.1 blocks implementation pia-9co.2. Preparation alone does not authorize execution.
