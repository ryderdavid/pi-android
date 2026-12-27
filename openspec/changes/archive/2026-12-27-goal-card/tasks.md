## 1. Host

- [x] 1.1 `goal.get` with tests against the real SDK, protocol document and bundle

## 2. App: line and sheet

- [x] 2.1 `GoalRules` and `GoalStore` with unit tests
- [x] 2.2 Line above the message box; the old widget only without data
- [x] 2.3 Sheet with checks, cost, time, Edit and Stop

## 3. App: cards and form

- [x] 3.1 Cards for the goal's messages, Carry on and Stop on a paused goal
- [x] 3.2 Form for a new or changed goal; `/goal` opens it

## 4. Verification

- [x] 4.1 Host, unit and static checks; CI
- [x] 4.2 Every state in light and dark and at text size 1.3, compared with the board (A35, then an emulator while another chat used the A35); real `pi-goal-loop` runs against the lab daemon: form to met, pause, reconnect, carry on once, stop, a goal set 400 messages back
- [x] 4.3 Install build 91 on the Fold8
- [x] 4.4 Roll out the Mac service with `goal.get` (roll73)
- [x] 4.5 Sign off (2026-12-27)
