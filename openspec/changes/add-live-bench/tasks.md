## 1. Rules for what shows and when
- [x] 1.1 `LiveBench.project`: cards, thresholds, active change, surface choice and order, as a pure function
- [x] 1.2 `LiveBenchState`: commit at the edges of an answer, pins, collapsed, Later
- [x] 1.3 Unit tests for every scenario that does not need a screen

## 2. Change and issues card
- [x] 2.1 Daemon: read changes, sections, tasks and issues; link them; `GET workspaces/:id/plan`; tests
- [x] 2.2 App: client, parsing, refresh rules, tests
- [x] 2.3 Card with sections, current section, issue ids and the disagreement notice

## 3. Fact cards
- [x] 3.1 Running command or search, changed files, pages read

## 4. Bench beside the chat
- [x] 4.1 Bench column in `StudioChatHost`; briefs, sources and expanded blocks open over it; Idea mode no longer gates the pane
- [x] 4.2 Surfaces on the bench and the one-line link in the chat

## 5. Collapse to the bar
- [x] 5.1 Bar above the composer with up to three segments; remembered
- [x] 5.2 Question in the bar with Later

## 6. Carry across a fold
- [x] 6.1 Bar and sheet on the narrow screen; surface input survives the fold both ways

## 7. Check on the test phone
- [x] 7.1 Static guards, unit tests, daemon tests
- [x] 7.2 A35 at an unfolded width and at its own width, light and dark, against the boards

## 8. What's next list
- [x] 8.1 Changes in progress, finished but not archived, ready issues; tap places a draft

## 9. Shortlist
- [x] 9.1 Catalog entry, renderer, prompt text, golden gallery, tests

## 10. Live test counts
- [x] 10.1 Init script, session variable, daemon route with previous totals, tests
- [x] 10.2 App: counts on the running card
- [ ] 10.3 Owner agrees to the init script on the Mac; install it

## 11. Delivery
- [ ] 11.1 Commit, push, CI, Beads
- [ ] 11.2 Daemon release and app build when the owner agrees
