## Component inventory
Reuse JobsViews Step, GenStepsBlock, PiType.body, PiType.monoSmall, PiIcon and existing status shapes. No existing shared first-line alignment.

## Decisions
Expose a first-line center alignment line from label Text using its trimmed height minus the distance between first and last baselines. Let Compose propagate it through the chat Column independently of detail. Center leading and trailing elements on it without extra text measurement or state. Preserve styles, gaps and controls.
