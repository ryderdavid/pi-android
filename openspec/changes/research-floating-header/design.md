# Design

Spec: board `research-floating-header`, revision 2, direction `a` (see `parity.json`).

## Decisions
1. **Header.** `PiPlacePill` in `PiFloatingPage(floating = true)`, as in Feed. Its line can be in the colour of something that is going on.
2. **Search.** While the search is open the page keeps the header and the fade it had: a bare field and arrow would stand on the list.
3. **What is a new answer.** A question that is not being looked up, whose last answer says something else than the one he saw, and which changed after he last looked. The time alone is not enough: renaming a chat changes it. The words alone are not enough either: they come from the Mac a moment after the answer, when he may have left already.
4. **Seen.** The question is open, nothing lies over it, the app is in front, and the answer has ended. Kept on the phone as a hash of the words and a time, for the last 600 questions.
5. **First start.** Everything that is there counts as seen.

## Component inventory
| Element | Built from |
|---|---|
| Header, fade | `PiPlacePill`, `PiFloatingPage`, `RoundButton` |
| Row and its dot | `SlimSessionRow`, the dot of a question that is being looked up, in the accent |
