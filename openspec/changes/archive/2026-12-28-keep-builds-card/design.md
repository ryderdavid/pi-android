# Design

**D1. What the Mac sends.** `projects` beside `builds` and `ready`: per project with a known build `{project, last: {label, at},
unfinished: [...]}`. Older apps ignore it, and with an older Mac the card behaves as before.

**D2. Unfinished work** is a worktree of the project, other than the main checkout, with commits whose content `main` lacks
(`rev-list --cherry-pick --no-merges`, so copied commits do not count) or with changed files outside `.beads` and `.claude`.
What is ready or in line is left out. The newest come first.

**D3. Its chat** is the newest conversation recorded in that folder. A worktree that a chat elsewhere made has none: it
goes by its branch and cannot be tapped.

**D4. Cost.** Two Git calls per worktree, so it is read in the background every 30 seconds and only while a phone watches.

**D5. Folded when idle.** The idle card has its own fold state and begins folded; the owner's choice for a busy card stays.

**D6. "Last build"**, not "went out": the record is made when the APK is signed, before it is installed.

## Component inventory

`DrawerFoldCard` (its `headline` and `headerEnd`), `SlimChip`, the text rows of the ready section, `relativeTime`. Nothing new is drawn.
