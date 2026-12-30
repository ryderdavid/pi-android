## Context
AssistantLink.driving currently treats the whole running turn and a trailing timer as screen use. AgentLiveStrip owns a view-only connection. Crew tools allow commands and files on the shared Linux machine but not browser or desktop control.

## Decisions
Track active browser and computer calls by tool call ID in AssistantLink. Bridge short gaps (3 seconds) to avoid flashing between clicks, but clear promptly at settle, disconnect or reset. Keep explicit screen help actionable. Do not infer use from general working mood. Keep the existing driving field and full-screen path.

Keep the current strip and its fold gesture. Add an accessible minimize action with a 48dp target. Replace the strip with a small monitor button while minimized; dispose the glance connection, not the computer. Restore folded on tap. Remember dismissal for that run across rotation and pauses; reset on a new run. Hide both inline controls when idle. Keep the manual full-screen entry available.

## Risks
Concurrent tool completions and stale timers must not hide ongoing work. Verify the run identity survives pauses. Compare with the existing chat design before delivery. Owner approved specialist browser and desktop use. Lend only the five browser/desktop tools. Give every specialist the same control.json via a private file link. Serialize screen turns across host processes with a nonblocking SQLite write transaction under the assistant directory, released at agent end, shutdown or process death. Reject contention rather than replaying stale clicks. Keep existing package approvals and delegation for consequential actions. Require the screen guard at specialist startup.
