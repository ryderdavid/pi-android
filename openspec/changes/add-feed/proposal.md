## Why

Ideas and reading are stored by `pi-feed`, but the app has no page for them and nothing fills the store regularly. The owner wants a feed as in Muse: news chosen from his interests and updates he can act on, streaming in. He chose the stream (direction b of `design/boards/feed`) on 28 December 2026.

An earlier "For you" list was removed (`remove-for-you-section`): it repeated the same project card and pushed his chats down. The feed has its own page, says why each item is there, and does not bring back what he dismissed.

## What Changes

- Sessions gets a third view, Feed, between Sessions and Tree. Newest first, with the filters All, For you, News and Saved.
- Items can be acted on: an idea starts in the assistant's chat, news can be discussed, saved, opened or dismissed.
- The assistant's process fills the feed during the day from the owner's interests. The interests are proposed from his projects, notes and calendar. He switches each on or off, adds his own, and edits the words the feed follows.
- An open release checklist and a routine that found a change appear in the feed and leave it when they are settled.

## Capabilities

### New Capabilities
- `feed`: what is in the feed, how it is filled, how it is shown and acted on.

## Out of Scope

- A bottom tab bar. The page is a view of its own so that it can move there later.
- Notifications. The feed never calls the owner.
- Mail as a source. The inbox check covers it.

## Impact

`pi-feed`, `pi-sign-off`, `pi-routines` in `pi-studio-extensions`; `idea-extension.mjs` in the daemon (lends the web, notes and calendar search); a new `studio/feed` in the app and the view in `SessionsScreen.kt`. It needs a daemon release, a new copy of the assistant's packages and an app build, each with the owner's yes.
