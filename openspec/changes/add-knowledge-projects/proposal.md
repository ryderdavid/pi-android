## Why
Connecting to a Mac, choosing a folder and consenting to engineering work are separate decisions. A reader should be able to start a Knowledge conversation without having to understand a repository picker.

## What Changes
Add a persistent Knowledge and Projects switch to the existing ceramic interface. Use independent host sessions, an authenticated briefing feed, scoped retrieval and a consent-driven handoff to an isolated project. Keep local runtimes available throughout.

## Impact
Add :knowledge-shell and /api/v1/control routes. Do not change the SDK envelope. Keep project sessions and terminals alive while browsing Knowledge.
