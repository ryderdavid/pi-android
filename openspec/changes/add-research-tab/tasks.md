## 1. A connection of its own
- [x] 1.1 `PiEngineHost` with a pinned workspace: pairing only, no engine on the phone, no parking or preloading
- [x] 1.2 A second `PiAppContainer` and `PiSessionViewModel`; service, Stop and `activeStudio()` for two sessions
- [x] 1.3 Coding never opens or preloads `knowledge` where Research is there (without any project known yet: 6.2)
- [x] 1.4 Tests: both work at once, one stopped, the service for two (`TwoSessionsLiveTest`)
- [ ] 1.5 The Mac lost and back with both open, once there is a page to see it on

## 2. Tuned for looking things up (daemon)
- [x] 2.1a What a research session leaves out: packages, skills, coding instructions (`research.test.ts`)
- [x] 2.1b Its own instructions: answer first, how far to look, say what is not settled
- [x] 2.2 Services and levels, resolved against the models that are there; what the daemon tells the app it knows
- [x] 2.3 The conclusion of each chat for the list
- [x] 2.4 One spare session, taken by a new question and replaced; gone first when there is no room; renewed when what it was started with changes
- [x] 2.5a Drawing as the assistant does: live views, the everyday cards that fit, his `CARDS.md`, his elements lent; a test that both come from one source
- [ ] 2.5b Real questions answered by each service, and the answers drawn and looked at
- [ ] 2.6 The app asks for a new chat with `fresh`, so that it gets the spare; time from tap to ready with and without it

## 3. The tab and its page
- [x] 3.0 What the list, the levels and the tab are made of (`ResearchLogic.kt`), and the calls to the Mac
- [ ] 3.1 Tab, icon, dot; list with conclusions; message box; header and menu
- [ ] 3.2 Compared with board revision 7: home, typing, working, answer, light, narrow

## 4. Levels
- [ ] 4.1 Pill and menu; the choice is kept and can change in a conversation
- [ ] 4.2 The limit card; compared with level, limit

## 5. Answers
- [ ] 5.1 Reading line, sources, Go deeper, Second opinion
- [ ] 5.2 Save to notes, Continue in Coding

## 6. Scratch goes
- [ ] 6.1 Its chats in Research only; links and notices lead there. Until then Coding answers "Couldn't start a new session" when it is asked for Scratch while Research is there
- [ ] 6.2 A coding chat always has a project; every fallback to Scratch asks for one

## 7. Rail
- [ ] 7.1 `PiTabBar` as a rail; tabs centred below on other windows; all tabs checked unfolded and upright

## 8. Handle
- [ ] 8.1 `PiPaneHandle`, the button, remembered width, text width, sources beside; compared with unfolded, wide, upright

## 9. Finish
- [ ] 9.1 Goldens entries, affected tests on the final code, land; then ask before any build or rollout
