## Component inventory

| Needed | From |
|---|---|
| Mic, Send | `PiComposerSendButton` |
| Stop | `PiComposerStopButton` |
| Flat disc | the resting look of `PiComposerSendButton`, lifted out as `piQuietDisc` |
| Icons | `PiIcons.Mic`, `PiIcons.Close`, `PiStopSquareGlyph` |

## Decisions

- Build 102 had the mic on the flat disc. The owner took it for a disabled button, so the flat disc now only means that.
- The name is set in the shared button, so no screen can forget it. An empty label sets none: the picture of the message box in Sessions must not offer a Send.
- The whole strip still stops voice when tapped; the disc only shows where. So it is not a second button for a screen reader.
- Send with nothing to send stays disabled. A watching app then finds the button and sees that it cannot be pressed.
- Nothing inside Send or Stop may clip or have a background with a shape. Compose gives such a part a node of its own, and Android then splits the button in three: one that can be pressed, one with the name, one that is called a button. Stop's disc is drawn instead.
