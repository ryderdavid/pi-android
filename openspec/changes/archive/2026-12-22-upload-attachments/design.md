# Design

## Decisions

### D1. The daemon's own connection, not Taildrop
It is already authenticated and runs over Tailscale. Taildrop puts a file in the Mac's Downloads folder with nothing that tells Pi its path or that it arrived.

### D2. Files live outside projects
`~/.pi/attachments/<date>-<random>/<name>`, folders 0700 and files 0600. A folder inside the project risks being committed, and `pi-android` is a public fork. Each upload has its own folder, so names are kept as they were and nothing is ever overwritten. An absolute path also survives moving a conversation to another project.

### D3. One streamed request
`POST /api/v1/attachments?name=…` with the raw bytes. The daemon writes to a hidden temporary file, then renames it, so a path it returns always holds a complete file. It answers with the path, size and SHA-256; the app compares both with what it sent and treats a difference as a failure. The limit is 2 GB (`maxAttachmentBytes`), and at least 1 GB of disk is left free. The 64 KiB limit on every other route stays.

### D4. The daemon cleans the name
Only the last path component is used, control characters and separators are replaced, leading dots are removed, and the name is cut to 180 bytes with its extension kept. The app's own cleaning is not trusted.

### D5. Uploads belong to the view model
They continue when the owner leaves the chat screen. A chip is the only record of an upload: when a chip is removed, its upload stops, and a file that had already arrived is deleted from the Mac.

### D6. Sending waits
A pure check decides whether a message's files are ready. It refuses while a file is uploading or failed, or when a file was prepared for another place (attached on the phone's engine, then switched to the Mac, or the reverse). The owner is told which file and the draft stays.

### D7. Which engine
The live connection decides. With no live connection, the saved target does, so a file attached while reconnecting is not copied to the phone by mistake.

### D8. No automatic clean-up
Earlier conversations name these files. Deleting them later would break those conversations.

## Risks
- **The app process dies during an upload.** The draft is lost as it is today; the daemon removes the temporary file when the connection drops.
- **A shared file's permission ends.** Retry then says the file must be picked again.
