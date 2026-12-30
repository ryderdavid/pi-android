## Component inventory

The goal's line and sheet for shape and spacing (`piInteractiveSurface`, `PiSheet`, `StudioCanvasHeader`), `PiShare` for the ring, `PiSpinner` for a job without steps, `PiSecondaryButton`, `PiDivider`, `PiIcons`. Nothing new in `ui/components`.

## Decisions

**D1. The line is made of the package's own lines**, so that it is there at once and without a question to the Mac. What does not look like a job is not guessed at: then the plain panel stays.

**D2. The sheet asks** with `jobsLoad`, every two seconds while it is open.

**D3. Hiding the terminal panel does not hide the card.** He hid the text and asked for this instead.

**D4. The ring counts finished steps**, so it never says more than was done. It is full only when the job is over.

**D5. The result stands in the second line.** On the board it was part of the title. With a long name or large text it was cut off there.
