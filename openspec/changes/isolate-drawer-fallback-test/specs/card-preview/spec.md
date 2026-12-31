## ADDED Requirements

### Requirement: Deterministic drawer fallback coverage
The drawer fallback test SHALL simulate an unavailable preview worker independent of machine settings.

#### Scenario: Local worker installed
- **WHEN** the fallback test runs on a configured Mac
- **THEN** it exercises phone absence, drawer preference and phone fallback without starting the installed worker
