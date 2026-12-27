# Design

## D1. The daemon makes and streams the file

`GET /api/v1/sessions/:id/export?format=html|jsonl&theme=<name>` asks the chat's own host for `session.export`, the same SDK call as before. The host only writes inside the project or the sessions folder, so the file is made in the sessions folder under a hidden name without `.jsonl`, which no list of chats shows. The daemon opens it, removes the name, and streams what it opened. Nothing stays behind, also when the phone goes away.

A chat that another daemon still holds during an update is refused with 409; it moves within minutes.

## D2. The phone keeps the export in its cache

One folder that is emptied before every export. The row, Save and Share take a path, so they need no change.

## D3. Import uses the upload that attachments use

`POST /api/v1/attachments` checks size, room and hash. The SDK copies the file into its own sessions folder, so the upload is deleted afterwards. The project's folder is always given, because the folder written in the file is usually one of another device.

## Component inventory

None: the existing export row, notices and file picker.
