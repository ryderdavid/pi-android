## Decisions

- **D1. The A35 is the reference.** A golden is a picture of one phone at one text size (384 × 832 dp, font scale 1.0). Another phone draws letters a little differently, so it cannot be compared with these.
- **D2. The release's code, a test's data.** The goldens are taken with the instrumented tests, because only they can open every sheet and give it the same words each time. A test needs the debug build. The app code has to be that of a release tag, and the tool refuses anything else.
- **D3. The pin comes from the composition.** Compose keeps for every group the file it was written in. The test collects these files while a golden is on screen, also from lazy lists and sheets. The hash of each file is stored with the golden. Code that draws nothing by itself, such as a colour rule, is not in it: `ui/theme` is pinned for all, and the picture catches the rest.
- **D4. A changed file is a question, not a verdict.** `stale` names the goldens whose code has changed. Whether they look different is for `check` on the A35.
- **D5. Comparing.** Pixels, with a tolerance for the rounding of blurs, and the places of all tagged parts within 1 dp. The system's bars are left out: they are not the app's.
- **D6. Nothing private.** The repository is public. Goldens hold practice data only. The figures of the crew are private artwork, so their screens are taken with the neutral icon the app has for a Mac without artwork.
- **D7. No gate.** Landing does not wait for a phone. The tool tells which goldens to look at.
- **D8. The app as it is used.** Coding and chat belong to a Mac in daily use, and look different without one. A practice Mac on the phone itself answers what these screens ask, and a recording of the real engine answers the settings. Nothing leaves the phone, except that one card (`cards/agent-places`) fetches its map.
- **D9. Unfolded.** An unfolded phone puts screens side by side, with parts a narrow phone never draws. The reference phone takes these with its display set to 870 × 657 dp.
- **D10. A screen that never rests** is caught at a fixed moment of a clock that the test turns by hand.
- **D11. The board is a view.** The pictures in `design/goldens` are the golden. `goldens.mjs board` lays them out as the board `goldens`, which is not in git.

## Not recorded

See `design/goldens/missing.json`, with a reason for each.
