# build-variants Specification

## Purpose

TBD - created by archiving change open-running-commands. Update Purpose after archive.

## Requirements

### Requirement: One APK variant
CI and releases SHALL build only the target-36 APK, and local builds SHALL use target 36 unless another target is named. CI SHALL build it once a night if `main` changed, when the build setup changes, and on request, and not for other pushes.

#### Scenario: Push to main
- **WHEN** a push changes app or daemon code only
- **THEN** the tests and guards run and no APK is built

#### Scenario: Build setup changed
- **WHEN** a push changes a Gradle file beyond the version number
- **THEN** CI builds modern36 and no sideload28

#### Scenario: Quiet night
- **WHEN** the nightly run finds that the newest commit was already built
- **THEN** it builds nothing

### Requirement: Waiting for CI is visible
The repository SHALL provide a command that waits for a commit's CI run, prints each job when it finishes, and fails when the run fails.

#### Scenario: Job finishes
- **WHEN** a CI job completes during the wait
- **THEN** its name, result and duration are printed within one polling interval

### Requirement: A failed run is not missed
The repository SHALL provide a command that shows the last finished CI runs of `main` without waiting, and the signed build SHALL show it before it begins.

#### Scenario: The last run failed
- **WHEN** a signed build begins after a failed run
- **THEN** the failure and the way to its log are printed, and the build goes on
