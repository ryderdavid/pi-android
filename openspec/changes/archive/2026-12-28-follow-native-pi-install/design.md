## Decisions

**D1. Read the installer's own file.** `current-version` is what the installer's `pi` command reads, with the same rule for a valid name. The package is `releases/<version>/node_modules/@earendil-works/pi-coding-agent`. Running `pi` to ask would cost a process and gives no folder.

**D2. Look in `<agentDir>/install`, then `~/.pi/agent/install`.** Tests and labs use a temporary agent folder but the real Pi.

**D3. Resolve at each use, not at the start.** The service runs for days. A chat keeps the version it started with; the next one takes the current one. Health reports the current one, or the last one known while Pi is being replaced.

**D4. `piDir` wins when it is set.** If that folder has no Pi, it is an error that names the folder. Falling back silently would run another version than the one asked for.

**D5. A range instead of one version.** With `pi update` in the owner's hands, an exact version stops the service at each update. 1.10 is what the host was written for; a new major version may change the SDK. The host's 472 checks pass on 1.12.0.

## Risks

- The installer keeps two releases. A chat that stays open over two updates can lose files that it has not loaded yet. Reopening it helps.
- A newer 1.x can still break the host. `node tools/sdk-host/test.mjs --pi <folder>` checks it.

## Component inventory

Nothing on screen changes.
