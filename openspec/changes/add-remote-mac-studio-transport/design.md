## Context
Source baseline ryderdavid/pi-android 060aa9549de780c31d07aa7d6e7c0fc37eaa57ac. The Android build uses -Ppi.targetSdk=28. The SDK pin lives in tools/pi-engine.lock.json. runtime.lock.json pins OS assets. The Android protocol client lives in app/pi/host and engine, while :protocol is a pure JVM module.

## Decisions
Use the fork's Node SDK host bundle and official Pi 1.10.0 on the Mac. A generic Pi CLI cannot supply the app-specific host.ready, session.open, ext UI or epoch semantics. Keep the UTF-8 JSONL line verbatim in an outer envelope. Use separate session-local envelope numbers for ordered replay of responses, requests, events and PTY data. Keep the inner event sequence and epoch intact. Retain 2,000 frames or 10 MiB, whichever limit arrives first. A stale cursor requires a consistent SDK snapshot with messages and a new replay cursor. Do not resend mutating prompts on disconnect.

Keep code roots configurable under ~/Code and knowledge under ~/.pi/knowledge. Enforce canonical paths for workspace reads. Treat a paired coding client as a privileged shell user. Bind Fastify on loopback 4173 under user launchd. Use a dedicated unused Tailscale Serve HTTPS port, never replace the default handler. Require bearer credentials for every HTTP and upgrade request. Keep the config private and Android credentials Keystore-backed. No secrets in URLs, logs or source.

## Migration and rollback
No local file migration. Each target owns independent session and workspace state. Switching never copies a prompt to another machine. Preserve local initialization and the existing runtime provisioning path. A paired device can disconnect and resume. To roll back, select local, unload this launch agent and remove only its dedicated Serve listener.
