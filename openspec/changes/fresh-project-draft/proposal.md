# Proposal

## Why
New chat must not show another conversation or require a project decision. The current welcome picker can reattach the last Mac conversation. A new session requested before attachment also leaves the old transcript visible.

## What Changes
Open a focused empty draft, inherit only the project, and let the owner clear it or choose a different project without losing the draft. Replace the welcome shortcuts and pairing dialog with the approved project sheet (design/boards/new-chat-project revision 4).

## Capabilities
### New Capabilities
- `fresh-project-draft`: project selection on an immediately usable empty conversation.

## Impact
Android Studio welcome, composer focus and new-session routing. Reuse existing Pi SDK and Mac APIs. Beads pia-uhm.
