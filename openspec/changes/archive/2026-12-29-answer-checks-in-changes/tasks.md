## 1. Implementation

- [x] 1.1 Mac: route, checks, delivery, sent state, with tests
- [x] 1.2 App: shared checklist, answering in the detail, sent state, with tests in light, dark, Chinese and large text
- [x] 1.3 App: reproduce the failing jump, then repair it
- [x] 1.4 Whole app against a real daemon with pi-sign-off; notes

## 2. Verification

- [x] 2.1 Check every scenario and record the evidence
- [x] 2.2 Release after the owner's yes and sign-off

### Evidence (2026-12-28)

- Send; Sent: ChecksLiveTest answers in the whole app; the chat's file has the answer, the real pi-sign-off records it, one item is left. change-tracking.test: two taps are one answer, a closed chat, a list in plain text
- A tap alone: SignOffHereTest (nothing sent, and the card's own store has the mark)
- No longer open: change-tracking.test (another card, answered in the chat, unknown items)
- Not delivered: change-tracking.test (still waits), SignOffHereTest (note and marks stay)
- Far back: with build 125 the jump did not arrive at a checklist 400 messages back and did at 100; now both arrive (ChecksLiveTest)
- Not there: written, not run
- An answer that the chat has dealt with leaves Changes after about 10 s
- Not tried: a chat of several MB over a phone connection
- Build 126 refused the answer for a chat still on roll100 (the owner, 2026-12-28); change-tracking.test now runs an older daemon that takes messages only
- Signed off by the owner, 2026-12-29
