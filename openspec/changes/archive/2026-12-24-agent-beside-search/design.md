## Decisions

- D1. The button is 48 dp, his body 52 dp with the feet 4 dp above the lower edge, so his head is 8 dp above the circle and clear of the filters. A dot marks news, a ring a question, a failure or approval; an amber dot means out of reach.
- D2. The bubble and the button both open his chat. It has up to two lines, or one plain line for trouble. Trouble is shown only after two seconds, because the connection is briefly down whenever the app returns.
- D3. The bubble hides while searching or while the keyboard is open. The button stays, so the field keeps its width.
- D4. The swipe is the existing `sessionDrawerSwipe`, attached around the whole screen, his page included. Maps and scrolled code keep their own swipes by its existing rules.
