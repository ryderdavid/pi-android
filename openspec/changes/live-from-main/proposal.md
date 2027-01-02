# Proposal

## Why
"When an item is merged to main it gets immediately deployed in the case of the daemon, or installed in the case of the APK. Since we have Git and we have the ability to roll back, we can always do that. This will take the place of the constant permission. I'm rapidly iterating on this." (owner, 2027-01-01). Today each release is asked for, then done by hand in about eight steps: version commit, landing, engine files, build, install, check, tag, note.

## What Changes
- A job on the Mac watches `main`. What changes the app is built, started once on the test phone and installed on the Fold. What changes the service is rolled out. Plans, drawings, notes and tests change nothing.
- It takes the newest `main` each time, so that several landings in a row go out together.
- Nobody asks for, joins or makes a release any more. A landing is the release. Work that is not meant to go out stays on its branch.
- The build number comes from the last release, not from a commit.

## Capabilities
### Modified Capabilities
- `build-line`: releases follow `main` by themselves.

## Impact
`tools/deploy.mjs`, a launch agent `com.pi.deploy`, `app/build.gradle.kts`, `tools/build-studio-release.sh`, `AGENTS.md`. Only this repository: the packages of pi-studio-extensions, and every other project, keep their rules.
