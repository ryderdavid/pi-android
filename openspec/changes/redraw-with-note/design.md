# Design

Board: `redraw-with-feedback` revision 3, direction `a`, screens start, offer, drawing, second, versions, failed, narrow (signed off 2027-01-02: "Yes" to "Build it as shown, with full-screen changes counting as versions too?").

## Decisions
- **D1. The answer is not rewritten.** The chat's file keeps the first version. The Mac keeps the others in `<library>/versions/<key of the first>/`: `versions.json` and one `<key>.html` each. The app asks for them by the key of the page in the answer, and shows the newest.
- **D2. Asked, not awaited.** A call of the app ends after 60 s and a redraw can take longer. `graphicRedraw {key, from, words}` starts it and answers at once; `graphicVersions {key}` says `{versions, state: idle|busy|failed}` and is asked every 2 s while it is busy. `graphicRedraw {key, stop}` ends it. `graphicPage {key}` gives the text of a version.
- **D3. What the redraw knows.** The page as it stands, his note, the question, the short answer, and what was read for that answer (the results of its tools, at most 24,000 letters). Only numbers from there. It looks up nothing new.
- **D4. A chart stays a chart.** A page composed by `pi.chart` is changed as its spec, by the model of the chat, and goes through `specFault` and the same look as before. Every other page goes to the designers, with the guide and the library.
- **D5. Each version has its own key,** so its own verdict. The library finds a judged version by that key among the versions, with the question of the first.
- **D6. One at a time** for a graphic. When the session ends meanwhile, nothing is busy any more, and the app says that it could not be redrawn.
- **D7. The full screen.** For a page with versions the message box starts a redraw with what he wrote, in the place of a message to the chat. The badge stands at the top right, in glass.
- **D8. The chat knows.** With his next question, Research is told which version stands there now and what it says.

## Component inventory
`GraphicStrip`, `GraphicJudge`, `PiTopBarIcon`, `PiSpinner`, `PiMenu` and `PiMenuItem` (versions; `about` is the note, `aside` is Latest), `PiIcons.History` with the number as in `BoardViewer.RevisionButton`, `piGlass` capsule on the full screen, `PageInChat`.

## Risks
- A note that asks for something that was not looked up cannot be met. The redraw then does what it can, and he can ask in the chat.
