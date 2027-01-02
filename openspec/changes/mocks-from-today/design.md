## Context

See the proposal. The parts, tokens and proof of the kit are described in `design/kit/README.md` and in the archived change `generated-mockup-kits` of pi-studio-extensions.

## Goals / Non-Goals

Goal: whoever draws a mock of a screen gets its look from the code of today, for that screen alone, in a few minutes.

Non-goals: taking all goldens again, a different look of the app, the tab bar.

## Decisions

### D1 Colours are calculated

The A35 hands out its screen in Display P3, and the PNG's numbers went into the WebP without the profile. P3 and sRGB share their curve, so the conversion is one matrix on linear values. Measured on goldens from three builds: the page `#fcf6e5` becomes `#fdf6e3`, exactly the theme's value; others land on it or one step beside it, because 8 bits were rounded twice. The same function converts new pictures and the old ones. Each golden's json says `"colours": "sRGB"`; that line keeps one from being converted twice, and `check` and `record` refuse to go on beside goldens without it.

### D2 Same look is current

After `check` has built the app and finds no difference in a golden's light and dark pages, it writes the hashes of the code it was built from into that golden's `code`, and the commit into `checked`. The pictures, places and the release they came from stay, so every later comparison is still with what was approved and small differences cannot add up. Hashes are read before the build. With `--no-build`, or for a folder of older pictures, nothing is marked, because nobody knows which code that was.

### D3 One fresh picture

`fresh <area/name>` takes exactly one golden's screen with practice data, in light and dark, to `build/fresh/` (not in git). It uses the text size Ryder has set, 87.5 %, which is also that of the kit; `--text 100` gives the golden's. Beside each picture stands the JSON that `design_board compare` reads, with the app's test tags as ids. A mock that uses the same words as `data-id` is measured without more work. It refuses areas, `stale`, `all` and more than one name.

### D4 Goldens one by one

`check` takes names and areas; `record` only names. Neither takes `stale` or `all`. A golden that is out of date is not work by itself: it is looked at when its screen is next changed or mocked. What differs is shown to Ryder, and only what he approves is recorded.

### D5 The crew's figures

Their artwork is private and this repository is public, so the kit has the neutral figure that the app draws without artwork, as the goldens do. The rings are `PiSpinner(around)`, which only `AgentTop` puts around a circle; its parts are private to its file. So the real component in the proof is `AgentTop` itself, with a crew that works, asks and has an answer.

### D6 A ring that turns

A ring is proven at a fixed moment: the renderer draws one frame, in which it is at its start, and the kit's sample says `at` in degrees. Who steps out of the Team icon has not arrived in that frame, so a scene can ask to be drawn as with Android's animations off (`calm`). Without `at` it turns with the app's duration. Reduced motion stops it, as in the app.

### D7 Component inventory

Feed: `PiPlacePill`, `RoundButton`, `PiChatEdge`, `PiDockScrim`, `PiComposerShell`, `PiTabBar` and `PiType` are in the kit. Missing and added as shared parts, because other screens have them too: `PiCardGroupRow`, `PiPrimaryButton` (compact), `PiTextAction`, `PiIconSquareButton`, `PiSpinner`. The fresh picture showed two forms of parts that the kit did not have: the filter as a menu where a narrow phone has no room (`Picker`), and the bar without Research. The menu itself and the notice with Undo are not in the kit; the mock says what they do.

### D8 Letters as wide as the app's

Android rounds the width of every letter to whole pixels, a browser does not: small text was 1 to 2 % wider in a mock, and a line of the Feed broke elsewhere. The token export measures the app's own text with and without that rounding and puts the difference into `--tracking-*`. It is not typed by hand.

## Risks

- Colours outside sRGB are cut off at its edge. Only photographs can have them.
- The commit that converts the goldens replaces about 620 pictures (68 MB).
- Another session may record a golden with the older tool. D1's line makes that visible.
