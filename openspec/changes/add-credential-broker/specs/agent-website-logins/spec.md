## ADDED Requirements

### Requirement: Chosen logins are offered
The broker SHALL offer the Rakazo agent only the 1Password logins listed in its settings, by title, site and field names.

#### Scenario: Listed login
- **WHEN** the agent lists its logins
- **THEN** the chosen items appear without passwords or codes

#### Scenario: Unlisted login
- **WHEN** a login in the vault is not listed
- **THEN** the agent does not see it and cannot use it

### Requirement: Every sign-in needs a fingerprint
The broker SHALL release a login only for the approved agent, item and site.

#### Scenario: Sign in
- **WHEN** the owner approves a sign-in and the agent's attempt is repeated
- **THEN** the login is filled on that site

#### Scenario: Password and code
- **WHEN** the same sign-in asks for the password and then a one-time code within five minutes
- **THEN** the owner is asked once

#### Scenario: Other site
- **WHEN** a login is requested for a site that is not one of the item's addresses
- **THEN** it is refused without asking the owner

#### Scenario: Not approved in time
- **WHEN** the owner has not answered after eight seconds
- **THEN** Rakazo is told that the login is not available, and the request stays open on the phone

### Requirement: Only the paired Rakazo
The broker SHALL answer only requests signed with the pairing key and SHALL ignore a repeated request.

#### Scenario: Wrong signature or replay
- **WHEN** a request is unsigned, wrongly signed, old or repeated
- **THEN** no item or value is returned and the owner is not asked
