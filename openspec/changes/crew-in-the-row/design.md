## Component inventory

`AgentCharacter`, `NamePlate`, `RoundButton`'s place and tag, `PiEdgeScrim`, `piClickable`, `PiType`, `PiMotion`. New: `CrewHeader`, which draws the header while his page is closed.

## Decisions

**D1. Who stands there.** One figure for each specialist, from the newest list of side conversations: needs the owner (at most a day old), running, or finished or failed within five minutes. Those who need him come first, then the order in which the work began, so that nobody changes places while they work. Four at most; the rest are a number at Team.

**D2. Places.** A step is a fifth of the width between the first and the last place, at most 84 dp. The group is centred. Where that would come closer to Team than a step, it moves left: with four beside him the row fills the width.

**D3. Nothing jumps.** All stand on the line on which his feet are when he is large, and the header keeps its height.

**D4. Trouble comes first.** If he cannot be reached or his page is open, he is large with his plate, which says so.

**D5. What he does** is told by his movement, the colour of his name and to a screen reader. His plate's words are not shown in the row.

**D6. The missing line.** `crew reply` answers "Passed on to [crew …]", and that makes a row as "Started" does.

**D7. Large text.** Names grow to 108 percent and no further, so that they are not cut off. A screen reader says them whole.

**D8. Nothing shows through.** The names have no plate, so the ground behind the row is solid down to them and fades below.
