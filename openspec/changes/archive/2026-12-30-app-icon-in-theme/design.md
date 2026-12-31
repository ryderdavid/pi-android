## What a launcher can show

Android reads an app's icon from its package. An app cannot draw it while it runs. What it can do is switch between components that have different icons. So there is one `activity-alias` for each icon, and exactly one is enabled.

Tried on the Galaxy A35 with One UI 8.5 and a small test app, 30 December 2026:
- The icon keeps its place on the home screen when an update moves it from the activity to an alias, and at every switch after that.
- The app goes on running, keeps its task, and the new icon opens that task.

The owner's Fold has One UI 9.0. Nothing switches there before he chooses the octopus.

## Decisions

- **D1. `MainActivity` stays what it is.** Notifications, shares and scripts name it. Only the launcher filter moves to `.icon.Pi` and its siblings.
- **D2. One icon for each built-in theme**: 12 master presets and the plain light and dark, by day and at night. Another theme gets the nearest accent colour in Oklab among those of the same brightness.
- **D3. The switch happens when the app is left** (`ON_STOP`, not while the configuration changes), off the main thread, and only if it is needed. While it is open the launcher is not on screen.
- **D4. One recipe, two places.** `PiOctoIcon.kt` draws it live in the exact colours of the theme for the settings and the start screen. `tools/octo-icon.mjs` writes the resources from the same numbers. Shadows need a blur, which a vector cannot have: four alpha masks are shared by all icons and tinted.
- **D5. The colours come from the code.** `OctoIconTest` checks the accents in the generated files against `PiThemeStudio`, so that a changed preset cannot leave an old icon behind.

## The recipe

Ground by day and octopus at night: `piAccentSurface` of the accent. Ground at night: the raised neutral button. Octopus by day: the neutral light surface, with the shadow of a button in a darker tone of the ground. No halo and no speckles: no button has them.

## Component inventory

`PiCardGroup`, `AppearanceSectionHeader`, the choice tile of the font settings, `PiAccentSurface` colours.
