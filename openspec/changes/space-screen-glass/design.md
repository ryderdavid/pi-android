## Decisions

### D1. Glass
`PiGlass.kt` in `ui/components`: a ground that records what it draws, and a surface that draws the same ground again behind itself, blurred, under a see-through ceramic body. It needs Android 12. Without it, or if it proves too slow, the body is more solid and there is no blur. It is used only on this screen: the chat keeps its opaque chrome, whose reason (no blur while text scrolls) still holds.

The buttons are as clear as on the board. The box and the note carry text and are more solid, because a page may have a bright photo under them.

### D2. Light or dark comes from the page
The page reports its background colour. The glass and the system bar icons follow its brightness, not the app's theme. If both agree, the owner's own palette is used.

### D3. Nothing hides under the glass
The page gets room at its top and bottom from the app, as padding of its root, so that its first and last lines can be scrolled free. Its background runs on underneath. A page with parts fixed to its window, or that measures itself by it, would ignore that; its window ends at the glass instead, on the page's own colour.

### D4. Out of the way
Scrolling down turns the box into one round button; scrolling up, reaching the top or tapping it brings it back. It stays while something is written in it. While a field of the page has the keyboard, the box is a button.

### D5. Writing to the chat
The box sends an ordinary message to the chat the space was opened from, with the name and id of the space in a last line, because the agent does not see what is on the screen. Until the answer is there, the note says that it is being worked on. When the turn ends the page asks the Mac for its present state. If the answer holds a card, the note leads to the chat, where it can be used.

### D6. The place on the page
A page that is loaded again with new data returns to where it was scrolled.

### D7. The blur gives up by itself
While the page moves, the time of each frame is watched. When most of 48 frames take longer than 24 ms, all glass becomes clear and more solid until the app starts again.

The blurred copy is as large as the page and shared by all glass. A copy of only the part under the glass was tried first: a web view paints only what its last drawing showed, and the rest of the page stayed blank after scrolling. `SpaceInChatTest` therefore looks at the pixels of the page, not only at its text.

### D8. The box changes shape
Box and button are one surface. Its left edge moves to the right end and back in 240 ms with the app's `emphasized` curve; the words go in the first half of the way and the sign comes in the second. The button is 52 dp, so the box's own corners make it round. The words keep their full width while the surface moves, so nothing is set anew in between. A turn halfway goes on from where it is. Size and fading are read in layout and drawing only. With animations off in Android it switches at once.

## Component inventory

| Element | Existing part |
|---|---|
| Glass | none fits: every surface is opaque. New shared `PiGlass.kt`, on `piCeramicSurface` and `piFloatingCapsuleShadow` |
| Back | the round button of the assistant's chat, as `PiGlassButton` |
| Box and small button in one | new shared `PiFoldingComposer` in `PiGlass.kt`, on `PiComposerShell` |
| Message box | `PiComposerShell`, `PiComposerField`, `PiComposerSendButton`; the shell can stand on glass |
| Note, saved label | glass with `PiType`, `PiSpinner`, `PiTextAction` |

## Risks

- **Blur over a live web page costs frames**, and an emulator can't show how many. Measured on the test phone before a release.

## Evidence (27 December 2026, emulator with Android 16)

- `SpaceInChatTest` (12 tests): first and last line free, the page really painted, place kept when new data arrives, asked and answered from the page, a waiting change stays visible, a dark page with a fixed part, and at a text size of 1.6.
- With the real packages, asked from the page in the assistant's chat and in an ordinary one.
- A live test failed three times because the card arrived after its 45 seconds. Measured since: the card took 8 to 45 seconds, as the package looks up its pictures first; its page ran 1.1 to 1.9 seconds after the card in 14 of 14 runs.
- **Not known:** how smooth the blur is on a phone. On the emulator the machine's load decided the numbers (36 to 53 ms with or without).
- The box folding into the button (`theBoxFoldsIntoTheButtonAndBack`): measured on pictures at a tenth of the speed, always smaller on the way, turned halfway without starting over, and the keyboard opens when the button is tapped. Its smoothness on a phone is not measured.
