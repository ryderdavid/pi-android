## Why

The field that starts a chat from the list takes only text. The owner wants to attach files there, choose the model, effort, Idea mode and project, and see the bar become the chat's composer when he sends.

## What Changes

- At rest the field reads "Start something new in" and the project, which opens the list of projects.
- Tapped, it grows into a small composer: model and effort, Idea mode, project at the top right, attachments, Send. Nothing else.
- On Send the bar moves to where the chat's composer is, the project closes up into the context ring, the message rises from the bar, and the list fades.

## Impact

`SessionsEntry`, the attachment code of `ChatScreen` (now shared), `FreshChat`, the Sessions layer in `PiRoot`. No change to the host or the daemon. Mockup: `design/boards/entry-attachments`.
