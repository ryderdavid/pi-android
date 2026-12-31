## Decisions
- **D1. Taught, not built in.** The instructions name forms by the shape of the matter (values over two things, things that last, a limit, a size, a mechanism) and never by its subject. The subject's own picture comes from what the session sees while it reads.
- **D2. Early and last.** That it should look at pictures stands with how to work, since it has to happen while it reads. What to draw stands at the very end, after the cards and after the owner's own rules about cards, because it decides between them.
- **D3. The assistant's text is not changed.** `COMPOSE` is put together from `COMPOSE_PARTS` and its examples, byte for byte as before. Research takes the parts and has other examples (`research-views.ts`).
- **D4. The examples are made from data,** so that they are always drawable, and are about a loud street and a shipping container: forms that are hard to make by hand, on subjects nobody will ask about.
- **D5. Shades that exist.** track, line, muted, text and accent go from faint to strong in every theme. Colours are never named in words, because the theme decides them.
- **D6. Measured on answers.** The same questions, on different subjects, are asked with the old and the new text. Two of them must stay plain. The owner tries questions of his own that were kept out of the text and out of these runs.

- **D7. Slips are mended on the Mac.** About one composed view in ten had one of three slips for which the app refuses the whole card: a named part that is not there, weights above 100, one card over several lines. `mendViews` puts these right when the answer is finished (`message_end`), before the app draws it for good and before it is saved. In Research only.

## Component inventory
Nothing new in the app: QuickView with Column, Row, Words, Draw, Meter, TimeTrack, Tabs and Slider, and the pi-ui blocks. For previews on the Mac, the scene `pi-ui` draws one block with `GenUiFence`.

## Risks
- Drawing too much. The last paragraph says what stays plain, and two of the questions check it.
- Slower answers, since a drawing is long to write. The time of each answer is compared.
