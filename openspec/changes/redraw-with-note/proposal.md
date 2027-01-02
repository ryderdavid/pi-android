# Redraw a graphic with his note

## Why
The owner, 2027-01-02: "When I provide feedback on a thumbs down, still save what was bad about the thumbs down version, but on that thanks noted button, you should offer to redraw the chart with the feedback, and it should redraw in place, with a little V2 indicator up in the top ... like the little history icon with the number of what version or iteration it is." He approved the board `redraw-with-feedback` on the same day, "with full-screen changes counting as versions too".

## What changes
- After a thumb down with words, the strip offers Redraw beside "Thanks, noted". Nothing is redrawn without that tap.
- The graphic is drawn again in its own place. The one that stands stays, dimmed, until the new one is complete. He can stop it, and try again when it fails.
- A graphic with more than one version has the history icon with its number at the top right; a tap lists the versions with the note that led to each.
- "Ask Claude to change this" on the full screen of a page makes a version too.
- The disliked version stays in the library with his words. Each version has a verdict of its own.

## Impact
- `pi-remote-daemon`: new `graphic-versions.ts` and `graphic-redraw.ts`; `graphics-library.ts`, `page-designer.ts`, `a2ui-catalog.ts`, `idea-extension.mjs`
- App: `GraphicVersions.kt`, `GraphicStrip.kt`, `A2uiPage.kt`, `A2uiSpaceScreen.kt`, `A2uiSessionStore.kt`
- An app or a Mac without this change shows no Redraw.

## Not in this change
Cards in the other chats (thumbs in the title line). Rewriting the answer in the chat's file.
