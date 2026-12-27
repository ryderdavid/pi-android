# Proposal

## Why

In a chat on the Mac, Export asks the Mac to write into the phone's own folder and then looks for the file on the phone, so it always fails. Import hands the Mac a path on the phone, which fails too (pia-jjr).

## What Changes

- Exporting a Mac chat makes the file on the Mac and brings it to the phone, where Save and Share work as they do for a phone chat.
- Importing a picked file sends it to the Mac first. `/import <path>` in a Mac chat means a path on the Mac.
- An imported chat belongs to the project that is open.

## Capabilities

### New Capabilities

- `chat-files`: Exporting and importing chats on both engines.

### Modified Capabilities

None.

## Impact

One new daemon route, one call in `remote-transport`, and `PiSessionSessionOps.kt`. No new screens. The SDK host and the phone's own chats are unchanged.
