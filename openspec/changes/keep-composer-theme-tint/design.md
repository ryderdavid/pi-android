# Design

## Context

`piCeramicSurface` paints both the header capsule and the composer. The composer adds its own white mix to the base colour and its own top sheen. `PiTheme.kt` requires light paper themes to keep their tint without `#FFFFFF` bleaching.

## Decisions

- **D1: No white mix in light themes.** The composer base is `surfaceContainerHigh`, as in the header. The shadow and focus glow separate it from the page.
- **D2: Page-tinted sheen.** The unfocused light sheen is `mixOklab(White, pageBg, 0.30)` at 55% alpha, the same tint as the highlight in `piCeramicSurface`. The owner chose this from a before/after mockup over removing the sheen.
- **D3: Dark themes unchanged.** Their 2.5% lift is not a visible problem.

## Risks

- Less contrast between composer and page in light themes. The mockup and a device capture are used to check it still reads as raised.
