## Component inventory

| Element | Built from |
|---|---|
| Space and fade at the top of his chat | `PiEdgeScrim` over the whole header, as before cf167538 |
| Ground of the names in the row | the surface of `NamePlate` (`piFloatingCapsule`) |
| Ring around whoever has the word | the circle in `AgentCharacter` (`Disc`), which gets a chosen state |
| Row, names, Team | `CrewHeader`, `AgentCharacter`, `PiType` |
| Line of a change | `SpeakerLine` |

Nothing new is drawn in a screen file.

## Decisions

**D1. The mock is measured, not remembered.** The comparing is done by `design_board`, action `compare` (`mocks-that-work` in `~/Code/pi-studio-extensions`); this repository only takes the app's boxes and picture. Rendering a board writes the box of every named part (`.renders/<revision>/<direction>-<screen>.json`). The check reads these and the boxes of the app's test tags, and compares them in dp. More than 1.5 dp apart fails. The space of the status bar is taken out on both sides.

**D2. Nothing is dropped in silence.** Each named part of the mock is mapped to a test tag, or listed under `agreed` with the owner's words and the date. A part that is neither fails the check. An agent cannot agree to a difference for the owner.

**D3. The same conditions.** Size of the mock, which is that of the owner's cover (444 x 701 dp, 1248 x 1972 px at 450 dpi, from his own screenshots; 392 x 870 was wrong), his theme, font scale 1, and the mock's words as data. Real data goes on top: one run with an answer as long as real ones.

**D4. Looking is a step.** The check writes one picture per screen with mock and app beside each other. Boxes do not show colour, a gap or a fade, so whoever builds opens that picture after each visible change and before saying that it matches. The final answer to the owner contains these pictures.

**D5. While building, not at the end.** The check runs after each part that can be seen. Tasks of a change with a mock name the screens they make true.

**D6. Private boards.** Their pictures do not go into this public repository. `parity.json` names the board and its revision; the board lies in `design/boards/` on this Mac and is excluded from git.

**D7. The ring.** Circle at full size, 2 dp of page colour, 2.5 dp of accent, all around the same middle, behind the figure. `AgentCharacter` draws it, because only it knows where its circle is.

**D8. The top of his chat.** As it was until 28 December and as in the coding chats: one `PiEdgeScrim` over the whole header, from the top of the screen to 34 dp below the plate (177 dp on the owner's cover). The conversation runs up behind the header and is never cut off. Change cf167538 put a solid ground down to the names, because names without a plate could not be read over text; `PiFloatingPage` with `PiBehind.Words`, which the first plan named here, is the same block and belongs to other screens. So everybody stands on his plate, made wider: `NamePlate`'s surface, 32 dp high, behind the names, and a short one for Team. Alone he looks as before.

**D9. The line of an answer.** It carries the time of the report and stands before it. The report's own heading with figure and name is not drawn in the shared thread, because the line says it.

**D10. The guard.** `PiEdgeScrim` and `PiDockScrim` outside shared parts fail always, not by count, except where a reason is written beside them. `border(..., CircleShape)` and drawn circles are a new rule, `ring`.

**D11. Mocks work.** A board is approved only for what it can show. It scrolls, reacts to taps and typing, and draws fades, shadows and movement with the values of the shared parts it stands for. The still board `take-over` had no scrolling and no fade, so the fade in the app was invented. Its next revision has both, and is signed off before the app is changed.

**D12. Extended, not redrawn.** The reference is the very screen that is changed, as the owner last knew it, not another screen that seems alike. It is redrawn first and held against his picture; only then something is added. A board begins with the screen as it is in the app and names what is new. The rest is not up for invention, in the mock or in the build.

## Risks

- The mock is a web page and the app is not: text widths differ by the typeface. Boxes of text are compared by their beginning and line, not by width.
