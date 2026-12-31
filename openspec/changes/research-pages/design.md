Board: `design/boards/research-pages` (direction a). The pages themselves: `research-own-pages`, `research-living`. Trial code and numbers: Beads pia-en6l.15, .16, .16.1.

## Decisions
- **D1. A fence of its own, not JSON.** The page is what stands in a fence `page`: style, markup, script. No escaping, so nothing breaks on a quote. It belongs to the answer and is kept with it. A limit of 40 KB.
- **D2. One host for pages and small apps.** `A2uiSpaceApp` gets a second source: a page has its text from the answer and saves nothing. The locked-down WebView, moving between card and full screen, pausing out of sight, the parked pages and the retry stay as they are. In the chat a page is as high as its content, up to two windows, and has no scrolling of its own.
- **D3. The kit comes from the app** (`assets/page/kit.css`, `kit.js`): colours from the theme, Roboto, switch, pills, slider, play button, tags, `pi.loop/drag/width/ticks/money/shade`. A new look of the app is a new look of old pages. Its description in the instructions is made from one list, and a test compares both.
- **D4. The app guards what the model forgets.** After loading, the kit raises letters under 12 px, gives a word its readable colour where it has less than 4.5 to 1, and reports script errors. This happened in 4 of 27 pages.
- **D5. The router only advises.** `liquid/d1.3-ultra` by OpenRouter, five kinds (`words`, `values`, `drawn`, `painted`, `photo`), as a hidden line for the model. 1.5 seconds at most; without an answer nothing is said. It sees only the question.
- **D6. Paint, then collect.** `paint` answers at once and goes on in the background, so Research reads meanwhile. `plate` waits for the picture and gives it with the places of its parts. `plate` cannot be called without the short answer. The Mac puts it into that message as ordinary text, before the call, so he reads it while it is painted, and list, Copy and notes have it too. Asked for it in the instructions, two of three models kept him waiting for the picture (81 and 163 seconds to the first word), and one ignored a reminder as well. The app shows text that an extension adds at the end of a message, before the message's first tool.
- **D7. What the painter is told** is one style guide (textbook plate, drawn, one view, flat ground, no words, calm) plus a line for the kind. An order has at most 800 characters and six parts. Long orders came back wrong; short ones passed at the first look in 5 of 5.
- **D8. The judge** is Claude Opus with high reasoning, ChatGPT Astra if that cannot answer. It is strict in the focus, where the picture teaches. What is a little off beside it never sends a picture back (the owner, 2026-12-31). Grotesque, disturbing, sexual or not fit for work prevents a pass anywhere. Three rounds, then the plate is refused and Research shows it another way.
- **D9. The judge has an exam.** Ten known pictures with a known verdict are kept with the tests. It is taken again when the guide or the judge's model changes, not in every test run, since it costs a few cents.
- **D10. States are edits** of the plate that has passed, so everything else keeps its place and he can switch between them.
- **D11. Pictures live on the Mac**, all in `<agent dir>/research-pictures/`, and the app gets them as it gets those of a small app. Each has a name that is never used again, so a chat that is continued elsewhere, forked or moved keeps its pictures. They stay when a chat is deleted (about 200 KB each).
- **D12. Limits:** two plates for an answer, 24 pictures for an answer, 6 dollars for a day (the owner, 2026-12-31; a setting of the daemon). When one is reached, Research draws or uses words, and says so once.
- **D13. Real photos** may stand in a page: `photo` takes an address that the picture search gave, keeps the picture with its source, and the page names the source.
- **D14. The list, Copy and Save to notes** take the words of the whole answer, also those written before the plate. A note gets the plate as a picture, not the page.

## Component inventory
`A2uiSpaceApp`, `SpacePage`, `A2uiSpaceScreen` (space-screen-glass, unchanged), `lockedDownWebView`, `GenPendingCard` (gets a height and changing words), `PiCard`, `PiTopBarIcon` with `OpenInFull`, `PiMoreAction`, `ChatChrome`. New: `ResearchPageCard`, the foot line under a page.

## Risks
- **A wrong picture that convinces.** The judge is good and not a doctor. The foot line says that a plate is painted and simplified; for the owner's own symptoms the words lead, and they carry the sources.
- **Many WebViews.** At most two are alive, as today. A page out of sight shows its ground at its known height.
- **Things that move.** The page stands under the short answer, so nothing above it moves; if he reads below, the list holds its place.
