## Spec
Board `design/boards/step-dots-closer`, revision 4, direction a, screens `closer`, `many`, `done`, `narrow`. The owner asked for 8 dp and signed it off on 2026-12-31 ("Yes").

## Decisions
- `RunningStepTrail` is shifted with `Modifier.offset`. The row (`SECOND_ROW_HEIGHT`) and its alignment stay as they are, so the running and the finished line keep the same height, and the chips do not move.

## Component inventory
- `ActivityGroupBlock` / `RunningStepTrail`: existing, only the offset is new. No new part.
