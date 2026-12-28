## Why

A small fix took about 20 minutes to reach the owner's phone. In the last six chats of this project, waiting for CI took 72 minutes, emulator tests 54 and signed builds 20. Of CI's 11 minutes, more than 9 build an APK that nobody installs.

## What Changes

- Nobody waits for CI. The tests run on the Mac first, then the signed build goes to the phone. CI checks afterwards in the background, and a failure is told when the next work looks, at the latest at the next signed build.
- The CI build of the APK runs once a night if there is something new, when the build setup changes, and by hand. No longer for each push.
- On the emulator, one run on the final code, and only the tests of what changed.

## Capabilities

### Modified Capabilities

- `build-variants`: when CI builds the APK, and how its result is looked up.

## Impact

`.github/workflows/ci.yml`, new `apk.yml`, new `tools/ci-status.sh`, `tools/build-studio-release.sh`, the working rules in `AGENTS.md`. No code of the app or the daemon.
