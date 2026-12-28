# Design

**D1. The check is in `build-line.ts`** (`offMain`), used by `tools/build-line.mjs` for `start`, by `rollout.ts` for
`deploy`, and in a weaker form (`landed`: contained in `main`) for `ready` and `join`. It fetches `origin` first; when
that fails nothing is built, because nobody can say what is missing. `.beads/` may have uncommitted changes, other
tracked files may not.

**D2. What a waiting build is.** Work that is on `main` will be built from whatever `main` is then, so its tip is the tip
of `main` (`tipOf`), and what it asks to go out is the commit that joined (`wantOf`). A branch that goes on after landing
therefore holds nobody up. Work that is not on `main`, from before this change, is judged as before.

**D3. Going back.** `deploy <commit> --older` skips the check, for a return to an earlier release.

**D4. Empty daemons.** After a deploy the script waits up to 90 seconds for idle sessions to move, then does what `retire`
does. A daemon with a chat that is working stays, and goes with the next deploy. The rules for what may stop are unchanged.

**D5. Sessions of the assistant.** They land finished work without a question, unless their text came from mail, pages or
files: then the owner's yes comes first, because what is on `main` goes out with the next build. Installing and releasing
still need his yes. A session begins at `origin/main` when the local `main` is behind it. Its own files are those that
differ from where it left `main`, not all that came to `main` since.

**D6. The list of projects** is kept like `StudioWork`: one small object per computer, replaced when the Mac answers.
After a failure it asks again after 1, 2, 4, 8 and then every 15 seconds while Sessions is open.

## Component inventory

Builds card: `BuildsCard.kt` as it is; the caption beside `PiPrimaryButton` says that all of `main` goes along. Nothing new.
