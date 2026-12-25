## Why

A command that waited 11 minutes for CI showed as one line in the chat that opened to nothing. The owner could not tell a wait from a hang. More than half of that wait was the sideload28 APK, which nobody installs: the Fold8 runs target 36.

## What Changes

- A shell command can be opened while it runs, with or without output. Open, it shows the whole command and says when nothing has been printed.
- A chat opened or resynchronised mid-command shows what the command had already printed.
- `tools/watch-ci.sh` prints each CI job as it finishes; AGENTS.md tells agents to use it as its own call.
- **BREAKING**: CI and releases build modern36 only, and target 36 is the default for Gradle and `build-studio-release.sh`.

## Capabilities

### New Capabilities
- `build-variants`: which APKs are built.

### Modified Capabilities
- `chat-activity`: what a running command shows.

## Impact

SDK host (`controller.mjs`, `state.mjs`, `commands/session.mjs`, bundle), `Transcript.kt`, `PiEngineSession.kt`, `HostEngineApi.kt`, `ShellBlock.kt`, both workflows, build defaults, docs. The Mac side needs a daemon rollout to take effect.
