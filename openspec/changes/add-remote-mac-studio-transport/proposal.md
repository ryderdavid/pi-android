## Why
A Fold8 user needs persistent access to Mac Studio projects while keeping Ubuntu and native Termux available when offline. The same phone should retain Pi's session, steering, tool and terminal behavior on both targets.

## What Changes
- Add an explicit local or Studio target, with Studio preferred after pairing and a user-confirmed local fallback.
- Carry SDK host JSONL and separate terminal streams over authenticated tailnet WebSockets. Provide workspace, file, change and snapshot APIs.
- Keep the existing ceramic theme, composer, rendering and local engines. Reserve control routes for the subsequent Knowledge and Projects change. Native canvases follow that change.

## Impact
New Node 24 service and Android remote-transport module. Narrow protocol and app integration. Target SDK 28 per owner override for debug, release and acceptance. Existing tailnet routes must remain intact. No public ingress.
