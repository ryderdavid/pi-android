# The mockup kit of Pi Android

The app's shared parts as working HTML, and its colours, type, spaces, shadows and fades as CSS variables. Design boards are made of these,
not of older boards. Every part is compared with a picture of the real component, in light and dark, in the theme and text size that Ryder
uses (Solarized, the phone's own font, text at 87.5 %).

    node tools/mockup-kit.mjs check      is the kit still that of the code? Takes a moment; landing runs it
    node tools/mockup-kit.mjs refresh    draws the components again and compares: about 1 minute, 2 to 3 in a new checkout. Run it as a job
    node tools/mockup-kit.mjs draw       only draws and compares, after a change to the kit's own files or samples

**You changed the app, and `check` says that the kit is out of date.** Run `refresh`. If nothing looks different, that is all: commit
`design/kit` with your change. If a part is named, its look has changed: mend `parts/<name>.html` with the component's code open beside it, look
at `.checks/<name>….jpg` (kit, app, difference), and run `draw` until it passes.

**A part is missing.** Add a scene to `app/src/preview/kotlin/app/pi/ui/a2ui/KitScenes.kt` that shows the component and draws nothing of its
own, a file in `parts/`, and an entry in `kit.json`: its `sources` are all declarations that decide how it looks, its `samples` have a `scene` for
the app and `html` for the kit. Then `refresh`.

`app/`, `tokens.css` and `proof.json` are written by the tools. Never edit them. Values come out of the running theme in `KitTokens.kt`.
The format is described in `packages/pi-design-boards/README.md` of pi-studio-extensions.

The pictures come from the Mac renderer (`docs/card-preview.md`), in ordinary sRGB. Colours come from `tokens.css`, never
from a picture.

**Before something new is drawn**, rebuild the screen as it is from these parts and compare it with a fresh picture of it
(`node tools/goldens.mjs fresh <screen>`, see `design/goldens/README.md`).

The crew's figures are the neutral ones that the app shows without artwork: the real ones are private and this repository is public.
