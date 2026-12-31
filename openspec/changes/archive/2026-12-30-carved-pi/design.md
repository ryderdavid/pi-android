## Decisions

- **D1. Two masks.** `tools/carved-pi.py` reads the outline from `studio_porcelain.xml`. For every point near it, it looks which wall of the groove it lies on and whether that wall faces the light, which comes from above and a little from the left. The result is one alpha mask for light and one for shadow. The app only tints them, so every theme works.
- **D2. The groove is drawn at 150 dp**, and the piece keeps that height in `WelcomePieces`: whole or not at all, as before.
- **D3. The lines are drawn, not baked**: they reach the edges of the page at any width. They sit on whole pixels, or one would look fainter than the other.

## Component inventory

`WelcomePieces`, `PiContrast.mixOklab`, the catchlight of `piSurface`.
