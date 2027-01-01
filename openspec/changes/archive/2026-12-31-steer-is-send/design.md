# Design

## Component inventory

- `UnifiedDeliveryCapsule` in `ChatComposer.kt`: the existing Steer and Follow-up pills. Nothing new is drawn.
- `PiComposerSendButton`: the button whose accessibility shape Steer takes over.

## Decisions

- **D1. The name is exactly "Send".** That is what the normal button is called, so other apps need no special case. The click label stays "Steer", so a screen reader still says what pressing it does.
- **D2. The button's contents are left out of the accessibility tree.** With any child, even an emptied one, Compose puts the name on a separate node inside the button that cannot be clicked. `clearAndSetSemantics` on the button, after its click, makes the button itself carry the name, as Send does.
- **D3. Follow-up keeps its name.** Exactly one button is called "Send", and it is the one Ctrl+Enter already uses while a chat works.
