# Proposal

## Why
The owner's recording of 2026-12-30: after +, the empty chat shows its project row for about 0.8 s, then the note "Beads is available but not initialized in this project" arrives and the row is gone. The chat screen counts every row except a date as conversation, so any note from an extension ends the empty chat before he can choose a project.

## What Changes
- Notes no longer start a conversation. The welcome and its project row stay until there is a message, a tool or another real row.
- The notes stay visible, above the welcome, drawn as in the chat.
- What follows the same rule stays with it: no + in an empty chat, the Idea mode hint, the unfolded message box, the subtitle.

## Capabilities
### Modified Capabilities
- `fresh-project-draft`: the project row outlasts notes.

## Impact
`ChatScreen`, `ChatScreenComponents`. Beads pia-fafy.
