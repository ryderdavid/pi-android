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

- **D12. Charts are composed, not drawn** (the owner, 2026-12-31, on a forecast drawn as a night sky: "a lot of glitz for something that others have solved ... should emulate those rather than try to make a game of it ... clean and not have any weird choices caused by not having the primitives at hand ... I wonder if a grammar of graphics would continue to help"). A page for values is a spec: one shared axis, rows, and marks in them (cells judged by limits, strips, bars and ranges, curves with points, bands and limits). Axes, room, places of words, colours and narrow phones belong to the parts (`page/chart.js`), so a chart has no script of its own.
- **D13. The chart that the field already uses.** Research names the chart that the best app or book of the field shows and composes that one. No scene, no game; rich by its rows. Interaction only where it explains something, as in the headphones page.
- **D14. Two ways, one library.** Charts: the tool `chart`, one call, one look. Things, places and processes: the designer (D8). Both end as a page, so thumbs, full screen and notes are the same.
- **D15. Small.** One idea, one screen (at most 380 high at 391 wide), at most 30 words, at most one control, no closing note. His own verdicts give the limits: liked before 2027-01-01 were 522 to 665 high with 10 to 38 words, the jet engine he turned down had 902 and 119 ("far too big for the screen and doing too much"). On the cover screen of the Fold 430 are free between title and message box, and the strip takes 48 of them: that gives 380. Height and words are measured, and a page beyond them counts as faulty.
- **D16. Built before his eyes, in about a minute.** One design. The whole picture stands in the markup, from the ground to the labels, so that it can be shown while it is written; the script comes last and only moves it. Replaces the two designs and the reader's choice of D8.
- **D18. The fast lane.** Astra draws with OpenAI's fast mode (`service_tier: priority`): 32 s instead of 45 for the same page, at twice the rate against the ChatGPT allowance. The owner said yes on 2027-01-01. Only the drawing uses it.
- **D17. Looked at afterwards.** Measuring, reading and small corrections happen in the page that already stands. A correction changes passages and never starts the page again.
- **D19. In the other chats the thumbs stand in the title line** (the owner on board `thumbs-elsewhere`, 2027-01-01: "In the title line"). The cards there are drawn by the app, often several in one answer, so a strip under each would take 48 dp three times. Comparison, chart, flow, sketch and free drawings (Draw, Canvas) have them; what asks, reports or plans has none. A block is known by its text, a surface by `a2ui:` and its id. The line that a tap opens is the strip's, under the card. What is said for a moment stands above the message box, as every notice of the chat.
- **D20. What those chats learn.** One library for all chats (`PI_GRAPHICS_LIBRARY`), also for the assistant, who has a folder of his own. When a chat starts, its instructions get at most three cards that he liked and three that he did not, those with words first: kind of card, question, his words. A hint and no rule. It is read once for a chat, so that a tap does not change the instructions of a running one. The designer of pages still learns from pages only.

## Component inventory
`PiCard` (without border here), `PiTopBarIcon` (thumbs and full screen), `PiTextField` in the strip, `PageFoot` (becomes the shared `GraphicStrip`), `A2uiSessionStore.call`, `PiMotion.expandFold/collapseFold`.

## Risks
- **Sameness.** Counted by D7; if three pages in a row look alike, fewer examples.
- **Few verdicts at first.** Seven to begin with: three liked, four not.
- **Time and money.** Three to four calls of a strong model for a page; timed and noted.
