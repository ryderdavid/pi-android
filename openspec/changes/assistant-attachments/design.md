## Decisions

### D1. The same upload as in coding chats
The app sends each file to `POST /api/v1/attachments` with `StudioUploads`. `POST /api/v1/agent/send` takes `files`, the ids of finished uploads, at most 20. The text may then be empty. The daemon looks up each id itself; a path from the phone is never used. An id that is not there is refused.

### D2. The message names the files, and carries no bytes
The daemon ends the message with

```
<attachments>
- /Users/…/.pi/attachments/<id>/<name> (2.4 MB)
</attachments>
```

So the inbox that survives a crash stays small, and a message that is handed over again still has its files. Pi adds a line to the text when it shrinks a picture. Whoever compares or shows the owner's words therefore stops at the end of this block.

### D3. `pi-computer` brings them to him
- **Pictures**: on `input` the package adds PNG, JPEG, GIF and WebP files of the message as images, up to 20 MB each. Pi shrinks them to what the model takes.
- **Files**: before a tool of his runs whose input names an attachment, the file is copied to the same path in his computer. It is his to change; an existing copy is not replaced. This also works after a restart or when his computer was built anew.
- **A specialist of the crew** works in the same computer. When the assistant hands him a file by its path, it is copied before the work begins.
- **Only what the owner sent here**: the id must be in a message of the owner in this conversation. Other uploads, such as those for coding chats, stay out. No link is followed.
- If the copy fails, the tool does not run and he is told why.

### D4. Offered only when all parts can do it
The package reports the status `files`. Only then do view and summary carry `files: true`, and only then does the app show the button. A message with files waits on the phone while the Mac does not say so, for example during a rollout. An older app shows a file as "File: name".

### D5. In the conversation
A `file` block has type `image` or `file`, name, size and id. For a picture the app loads `GET /api/v1/attachments/:id/preview`: a JPEG of at most 1600 px that `sips` makes and that is kept beside the file. The app keeps previews in its cache folder and deletes them with Clear.

### D6. A field or a command takes no files
What is typed for a waiting field goes to that field alone, and `/` and `!` are commands. Staged files then stay for the next message.

### D7. Formats the model cannot take
HEIC and the like are turned into JPEG on the phone, with the code coding chats use. If that fails the original goes.

## Component inventory

| Element | Built from |
|---|---|
| Sheet | `AttachmentPickerSheet`, without the workspace mention |
| Chips | `StagedFileChip`, with the picture in place of the icon |
| Attach button | the round control of `AgentModelMark`, the coding composer's icon |
| Picture in the chat | `PiShapes`, `piClickable`, `PiImageViewer` |
| File in the chat | the owner's bubble with `PiIcon` and `PiType` |

## Risks

- A file for him leaves the Mac when a cloud model reads it, as with coding chats.
- Pictures make the session file larger, as his own screenshots already do.
