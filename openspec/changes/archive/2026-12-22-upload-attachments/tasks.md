# Tasks

## 1. Daemon
- [x] 1.1 Upload and delete routes with streaming, limits, name cleaning, private storage and SHA-256. Verify with tests for each storage scenario.

## 2. App
- [x] 2.1 `StudioApi` upload with progress, cancel and check of size and hash, and delete. Verify against a real daemon from the JVM test.
- [x] 2.2 Uploads owned by the view model, and the check before sending. Verify with JVM tests, including removal during an upload and retry.
- [x] 2.3 Route picked, shared and oversized-image files to the Mac in Mac sessions. Chip with progress, failure and Retry.

## 3. Verify
- [x] 3.1 Unit tests and static guards.
- [x] 3.2 On the Galaxy A35: attach through the real composer against a test daemon, compare bytes, then cut the connection and retry.
- [x] 3.3 Roll out the daemon and install on the Fold8.
- [x] 3.4 The owner attaches a real file on the Fold8 and it reaches the Mac.
