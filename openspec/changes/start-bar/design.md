## Decisions

### D1. Its own draft
The view model holds a `ComposerDraft` and `StudioUploads` for the start bar, apart from the open chat's, so neither takes the other's files. Uploads belong to the Mac, not to a project, so the project can be changed after attaching.

### D2. Choices are held for the new chat
Model, effort and Idea mode are set in the new session before its first message goes out, in one held action. What was not chosen is left to Pi's own defaults. If setting them fails the owner is told and the message still goes.

### D3. One movement, drawn above both
`StartHandover` knows where the bar was and where the chat's composer is. A layer above both moves a copy of the bar from one to the other and fades into the real composer, which follows it. Rows of the transcript are only drawn displaced: their heights never change.

### D4. Without animation
With animations off the chat opens at once.

## Component inventory

| Element | Built from |
|---|---|
| Bar | `PiComposerShell`, `PiComposerSendButton`, `PiComposerText` (taken out of `PiComposerField`) |
| Model and effort, Idea mode | `UnifiedModelThinkingCapsule`, `IdeaModeChip` and their sheets |
| Paperclip | `PiComposerAttachButton` (was the assistant's) and `AttachmentPickerSheet` |
| Attached files | `ComposerAttachments` (taken out of `ChatDockStatusAndWidgets`) |
| Project | new `PiQuietPill`, `PiMenu` |
