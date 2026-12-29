# Spec Delta
## Purpose
Only ask the owner about a release available to try.
## ADDED Requirements
### Requirement: Sign-off follows verified availability
Changes SHALL expose and accept outstanding release checks only with verified delivery, at the Installed stop, independently of ordinary questions and build controls.
#### Scenario: Only planned, on main, signed or partially installed
- **WHEN** a checklist exists but any required installation is unverified
- **THEN** it neither prompts nor counts in Needs you or the dot, an answer is rejected, and unrelated earlier actions remain available
#### Scenario: Direct delivery
- **WHEN** the assistant is running the relevant package version or a matching direct activation receipt exists
- **THEN** the change can offer sign-off at Installed without a phone build
#### Scenario: Mixed release
- **WHEN** only the Mac part changes
- **THEN** the verified phone part is preserved and the new Mac part must be verified before sign-off
#### Scenario: Rollback
- **WHEN** a target moves back before the change
- **THEN** waiting checks stop being actionable without marking them answered
