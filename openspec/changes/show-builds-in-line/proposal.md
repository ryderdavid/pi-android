# Builds in line

## Why

Several chats end in a release at the same time. The owner cannot see which is building or what is next, and a later build can go out without the work of an earlier one.

## What Changes

A foldable Builds card at the top of the Sessions drawer shows what is building, what waits behind it, and whether each later build contains the ones ahead. Tapping a build opens its chat.

- Card only when needed: show the Builds card at the top of the Sessions drawer only while a build is running or waiting
- Order of builds: list builds by project with the first one out on top, each with its state and branch
- Missing work is visible: warn when a waiting build lacks the commits of a build ahead of it
- Open the originating chat: open the chat that a build came from when its row is tapped
- Build without a chat: say that a build was started outside a chat and leave its row inactive
- Ask for the missing work: send a request to the originating chat to add the missing build
- Refuse an outdated release: refuse a release that lacks a build already shipped or ahead of it in line
- Interrupted builds: remove a running build from the line when its process is gone

## Capabilities

### New Capabilities

- `build-line`: Card only when needed; Order of builds; Missing work is visible; Open the originating chat; Build without a chat; Ask for the missing work; Refuse an outdated release; Interrupted builds

### Modified Capabilities

None.

## Out of Scope

- Build scripts of projects other than pi-android
- Starting, cancelling or reordering builds from the card

## Impact

The Sessions drawer, the Mac daemon and the pi-android release script. No card is shown when nothing is building or waiting.
