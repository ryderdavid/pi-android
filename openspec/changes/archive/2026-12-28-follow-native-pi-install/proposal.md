## Why

The owner moved to Pi's native installer on 28 December 2026. It keeps Pi in `~/.pi/agent/install/releases/<version>` and names the current one in `current-version`. The Mac service had the old npm folder written into its configuration and accepted only Pi 1.10.0. That folder is empty now, so no chat can start.

## What Changes

- The Mac service finds Pi through the native installer, each time it starts a chat. After `pi update`, new chats use the new version without a rollout.
- `piDir` in the configuration becomes an override for another installation. Setup no longer writes it.
- Pi 1.10 or newer is accepted, below 2.0. Before, only 1.10.0 was.
- The npm folder is no longer looked at.

## Capabilities

### New Capabilities

- `studio-pi-install`: which installation of Pi the Mac service uses.

### Modified Capabilities

- (none)

## Impact

- `pi-remote-daemon`: `pi-install.ts` (new), `config.ts`, `server.ts`, `session.ts`, the scripts that named the npm folder
- The Pi inside the Android app is separate and stays at 1.10.0.
- This Mac's configuration loses its `piDir` line at the rollout.
- Beads: pia-zb5
