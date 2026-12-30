## Why

The screens built since 24 December were held against their boards on a real phone (pia-e3b6.4). Most match. Team, Feed, Changes, the Mac folder and the release checklist differ in places. The owner asked for the final version of each: the app's own spacing and cards, plus the corrections. He signed off the board `made-right` revision 8, direction a, screens `team`, `member`, `feed`, `changes`, `folder` and `checklist` on 30 December 2026 ("Build it all").

## What Changes

- **Team:** a job at work has a bold title, its activity in the accent colour and an arrow. The name of somebody at work is no longer in the accent colour. "Thinks with" also names the model.
- **Feed:** the filters stand under the title, as high as in Sessions, and stay there while the list scrolls. When it was updated stands under the title, without the next time. News has the newspaper. The button of an idea says what the owner gets.
- **Changes:** what was closed today is the first stop of the line. Stage names are as large as a row title.
- **Mac folder:** the gaps in the path are equal, and what can be tapped takes no room of its own.
- **Checklist:** while not everything works, the sentence above the button says what closes and what stays open.
- **Rules:** groups of settings are split by 2 dp; lists of sessions, builds and changes are one card with thin lines.

## Capabilities

### Modified Capabilities
- `assistant-team`, `feed`, `change-tracking`, `mac-subfolder-navigation`, `agent-cards`, `ui-consistency`

## Impact

- App: `CrewParts.kt`, `TeamScreen.kt`, `AgentScreen.kt`, `FeedView.kt`, `FeedModel.kt`, `ChangesPane.kt`, `PiLine.kt`, `WorkspaceExternalPicker.kt`, `A2uiSignOff.kt`
- `pi-studio-extensions`: `pi-feed` (the words of the button), `pi-sign-off` (what stays open)
