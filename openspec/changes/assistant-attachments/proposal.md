## Why

The owner can only send text to his assistant. Coding chats take pictures and any file. The assistant needs the same, but he works in a computer of his own and cannot read the Mac, where uploads land.

## What Changes

- His message box gets an attach button: photos and videos, any file, a picture from the clipboard.
- Files go to the Mac with the uploader that coding chats use, in full quality, with progress, retry and remove.
- He sees attached pictures at once. Any attached file is in his own computer when he uses it.
- The conversation shows what was attached: pictures as pictures, other files with name and size.

## Capabilities

### New Capabilities

- `assistant-attachments`: sending files to the assistant, how he gets them, and how the conversation shows them.

## Out of Scope

- Sharing from another app straight to the assistant. That still goes to the coding chat.
- The assistant sending files to the owner.
- Rakazo as the assistant's engine: no attach button there.

## Impact

- App: `studio/agent`, `AttachmentPickerSheet`, `StagedFileChip`, `StudioApi`.
- Daemon: `attachments.ts`, `agent-routes.ts`, `assistant-link.ts`, `assistant.ts`.
- `~/Code/pi-studio-extensions`: `packages/pi-computer`. This change is the only plan for both repositories.
