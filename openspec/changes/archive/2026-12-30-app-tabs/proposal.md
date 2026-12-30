## Why

Build 129 put the feed and the team into a bar that stood only in the assistant's chat. From Sessions there was no sign of either, and the owner took both for lost. He wants one bar for the whole app, with coding on it.

## What Changes

As in `design/boards/persistent-bar`:
- A tab bar for the whole app: Agents, Artifacts, Feed, Coding. Agents is an octopus of our own in the line style of the other icons, Coding is the icon set's pi.
- Agents always opens on the assistant's chat. His team is a page of that chat, reached at its top right.
- Artifacts is the gallery of what was made for the owner.
- Coding opens on the list of chats. A chat opens over it, and unfolded the two stand beside each other.
- The list goes by what is happening: needs the owner, working, recent. Projects are a row of filters. What is older than a week is folded.
- New chats start from an entry field at the bottom of the list, which says for which project.

## Capabilities

### New Capabilities
- `app-tabs`: the bar and what each tab opens on.

### Modified Capabilities
- `feed`: its tab stands in the app's bar.
- `sessions-bottom-dock`: the list's order, filters and entry field.

## Impact

`PiRoot.kt`, `ui/navigation`, `ui/screens/SessionsScreen.kt` and its controls, `ChatScreen.kt` and `ChatTopBar.kt` (the way back, the space below), `studio/agent`, `studio/made`, `studio/feed`, `ui/components/PiIcons.kt`. No change on the Mac.
