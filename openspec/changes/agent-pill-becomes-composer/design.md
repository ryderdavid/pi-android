## Decisions

- D1. Two copies. The pill in the drawer is an ordinary part of it. While the drawer is partly open over the agent's chat, that one is not drawn and `SessionDrawerHost` draws another above the drawer, which ends in the message box's measured bounds. Both decide from the same snapshot values, so they never show together or both vanish.
- D2. One value, the drawer's position, drives everything, so a finger, the button, the back gesture and a tap give the same picture.
- D3. The message box layer is the real box's own composables without focus or semantics, and is opaque from two thirds on, when the pill's material and shadow fade. At the end the real box is uncovered with nothing changing.
- D4. Over another chat, or while searching, the pill just moves with the drawer. Opening his chat from there changes the destination at once, so the same rule applies.
- D5. A destination change under the drawer has no transition of its own; the drawer uncovers it.
- D6. The list runs behind the pill to the bottom of the screen and fades like a conversation behind its message box.
