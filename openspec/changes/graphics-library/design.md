# Design

Board: `graphics-thumbs` revision 5, direction `a`, screens rest, liked, disliked, dark, narrow (signed off 2026-12-31: "Yes" to "Build the thumbs as shown now?").

## Decisions
- **D1. The strip is a shade, not a line** (the owner on revision 4). Card and strip have no stroke. The strip, and the open line below it, is the card's colour with 6% of the text colour; the field lies in it in the card's colour.
- **D2. A tap is a verdict.** The same thumb again takes it back, the other one changes it. The line opens with a tap, closes after 6 s if nobody touched it, 2 s after leaving it empty, and stays while it has words. Sending says "Thanks, noted" for 2 s. Nothing ever asks a second time.
- **D3. A graphic is known by what is in it:** the first 24 hex digits of the SHA-256 of its trimmed text. The app sends that name, never the page (`a2ui.call` takes 4 KB); the Mac finds the page in the chat. So the verdict also stands when the chat is opened again.
- **D4. Calls:** `graphicLoad {key}` gives `{verdict, words}`; `graphicRate {key, verdict: liked|disliked|none, words?, look?}`. `look` is the theme, the width and whether it is dark, so that the Mac can show a design as his phone does.
- **D5. The library** is `<agentDir>/research-library/<key>/` with `page.html` and `entry.json` (question, answer, form, verdict, words, when), and a picture for each look, made when it is first needed. Private folder, never in the repository. A verdict taken back removes the entry. Only what he judged is in it, not the designs that were passed over.
- **D6. Shown in his present theme.** The first liked pages were light and the first disliked ones dark; shown that way, the theme could pass for the reason.
- **D7. Both sides, and the fitting ones.** At most four liked and four disliked pages, those of the same form first (values, thing, place, process), then the newest. The designer is told to take over the quality, never a subject, a layout or a drawing.
- **D8. The designer** is the strongest model of the owner's Claude sign-in and sees only the facts, the guide and the library. Two designs at once. A reader who sees the same library chooses, and names faults. Those are put right as edits of passages, not by writing the page again.
- **D9. The look:** Chrome on the Mac draws the page at his width and theme, opens it and uses its first visible control. Measured: script errors, words on words, words cut off. Without Chrome there is one design and no look, and the page is marked so for the log only.
- **D10. Where the numbers go, Research does not decide for words by itself.** The router's advice "words are enough" is no longer given, since it has read nothing. A ready table is no way out for values.
- **D11. Time:** the short answer stands at once; the goal for the finished page is under two minutes. Each part is timed in the tool's details.

## Component inventory
`PiCard` (without border here), `PiTopBarIcon` (thumbs and full screen), `PiTextField` in the strip, `PageFoot` (becomes the shared `GraphicStrip`), `A2uiSessionStore.call`, `PiMotion.expandFold/collapseFold`.

## Risks
- **Sameness.** Counted by D7; if three pages in a row look alike, fewer examples.
- **Few verdicts at first.** Seven to begin with: three liked, four not.
- **Time and money.** Three to four calls of a strong model for a page; timed and noted.
