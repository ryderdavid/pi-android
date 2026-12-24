# Share the composer's parts and check that screens use them

## Why

The agent's message box was built from scratch. It has its own shadow, border, padding and text layout, so its text sits too low and it does not match the main composer. Nothing in planning, review or CI noticed. The agent chat also prints the names of internal tools ("Remember · Shell"), which say nothing to the owner.

## What Changes

- One set of composer parts (surface, rim, text style, Send, Stop) used by the main composer and the agent's message box
- The agent's header buttons, name plate, bubbles and edge fade use the app's existing surfaces and shapes
- Text in the agent's message box is centred on its buttons on one line and grows upwards on several
- The agent's steps show what he wrote about them, and nothing when he wrote nothing
- Text everywhere in the app has the same space above its first line as below its last. Since a library upgrade the last line kept extra space (the owner asked for the app-wide fix on 2026-12-24)
- A guard in CI fails when a screen adds its own shadow, gradient, colour, text size, corner radius, text field or stock Material control instead of a shared one. Today's uses are recorded and may only become fewer
- Planning rules: a design that adds UI names the existing component for each new element and says why where there is none

## Capabilities

### New Capabilities

- `ui-consistency`: Shared composer parts; Screens are built from shared parts

### Modified Capabilities

- `agent-chat`: Minimal agent screen; Steps in the owner's words

## Out of Scope

- Reworking the older screens the guard records
- Changing how the main composer looks, apart from the space around text of several lines
