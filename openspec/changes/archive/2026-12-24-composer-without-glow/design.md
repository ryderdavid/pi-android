## Decisions

- The shadow has a radius of 14 dp, a spread of -6 dp and an offset of -8 dp, so it ends at the box's lower edge whatever is below.
- The rim runs from the accent to 60 % of it at 70 % opacity. Bash mode keeps its own rim colour, and a working box keeps its breathing rim; neither glows.
- `piFloatingCapsuleShadow` loses `glowColor`, which nothing else uses.
