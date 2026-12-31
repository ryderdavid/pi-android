## ADDED Requirements

### Requirement: Hosted compiler memory
Both hosted Android compilation workflows SHALL budget four GiB for Kotlin.

#### Scenario: Hosted build
- **WHEN** JVM or APK compilation runs on the hosted runner
- **THEN** its Kotlin daemon receives the same increased heap without changing local settings
