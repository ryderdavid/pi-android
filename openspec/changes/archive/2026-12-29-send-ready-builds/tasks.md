## 1. Implementation

- [x] 1.1 Ready list, `ready` command, sending and what leaves the list, with tests
- [x] 1.2 Daemon: the ready list for the phone, the message, POST builds/send, with tests
- [x] 1.3 Card: ready section, ticks, button, merging state, folded count, in English and Chinese, with emulator tests
- [x] 1.4 AGENTS.md and docs: ready when finished, join after the owner's yes

## 2. Verification

- [x] 2.1 Check every scenario and record the evidence
- [x] 2.2 Release after the owner's yes and sign-off

### Evidence (2026-12-28)

- Ready work; Not yet merged: build-line.test (list, commit count, real daemon to a socket), BuildsCardTest (alone, folded), BuildsLiveTest
- Send as one build: BuildsLiveTest taps two and Build in the whole app and finds the message in the leading chat; build-line.test (a second tap sends nothing)
- The message cannot be delivered: build-line.test (the line is as before). The notice on the phone was not provoked.
- Installing: build-line.test and BuildsLiveTest read the sentence in the message
- Merging in line: build-line.test (while the chat works, and after it stops), BuildsCardTest (picture looked at)
- Gone out; The build failed: build-line.test, with cherry-picked commits on a release branch
- Signed off by the owner, 2026-12-29
