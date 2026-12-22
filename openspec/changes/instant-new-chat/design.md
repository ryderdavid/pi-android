# Design

## Decisions

- **D1: a view-model marker, masked at one point.** `UiState.fresh` is set when a new chat is requested. `ChatScreen` draws `state.withFreshChat()`, which hides the previous conversation. The real state underneath stays correct, so a failed open only has to clear the marker.
- **D2: hold, never misdeliver.** While the marker is set, `send`, `sendFollowUp`, prompt commands, bash, Idea mode and everything through `call` queue in order. They run after the new session is attached. The new-session command itself is the one exception.
- **D3: sent messages show at once** as normal bubbles in the fresh chat, and are replaced by the session's own rows when delivered.
- **D4: failure gives everything back.** Held message text and images return to the composer ahead of anything typed since. Held settings and commands are dropped.
- **D5: opening another conversation wins.** It clears the marker by the same rule as D4. Each marker has an id, so a late finish cannot clear a newer one.
- **D6: only what the owner asked for.** Quiet session replacements (folder chooser, handoff) keep their own flow.
- **D7: ready means history loaded.** Attaching a session replaces the visible rows with its history, so held messages wait for that load (at most 5 s) as well as for the engine. Found by the live test: an earlier delivery was wiped from the screen.
- **D8: a fresh process never continues the last session.** The computer connection always asked for the folder's newest conversation, usually the running one being left, so two processes shared a file. The process opened for a new chat is now recorded by id and asks for an empty session. Scratch still opens its latest file by the daemon's rule and is replaced in place.
