## ADDED Requirements

### Requirement: Always there
The assistant SHALL run without an open chat, phone or coding session, and SHALL continue its work after its process or the Mac restarts.

#### Scenario: Killed while working
- **WHEN** its process is killed in the middle of a task
- **THEN** it starts again by itself and continues the task or says what it could not finish, without the owner asking

#### Scenario: Nobody connected
- **WHEN** a scheduled check is due and no phone or chat is open
- **THEN** the check runs

### Requirement: Kept to its own computer
The assistant SHALL have its own machine and screen, and SHALL NOT reach the Mac or the home network except for the services listed for it.

#### Scenario: Another device at home
- **WHEN** it tries to open an address on the home network that is not listed
- **THEN** the connection is refused

#### Scenario: Link for the owner
- **WHEN** it makes a page for the owner, such as one to take over its screen
- **THEN** the page is reachable only on the owner's private network

### Requirement: Mail needs the owner's yes
The system SHALL send a message in the owner's name only after he approved exactly that text and those people, and the assistant SHALL NOT hold a credential that can send it another way.

#### Scenario: Changed after approval
- **WHEN** the text or a recipient changes after the owner approved
- **THEN** the approval no longer counts and nothing is sent

#### Scenario: Approved while the assistant is off
- **WHEN** the owner approves a draft while the assistant is not running
- **THEN** it is sent once, and the assistant learns of it when it is back

#### Scenario: Cut off while sending
- **WHEN** the service stops between starting to send and hearing the result
- **THEN** the draft says that it is not known whether it was sent, and it is not sent again by itself

#### Scenario: The assistant claims an approval
- **WHEN** the assistant says that the owner has agreed, but he has not approved the draft
- **THEN** nothing is sent

### Requirement: Quiet by default
The assistant SHALL write unasked only within the owner's hours and only when something needs him.

#### Scenario: Nothing found
- **WHEN** a scheduled check finds nothing that needs him
- **THEN** he receives no message

### Requirement: A way back
The change SHALL keep the present assistant ready until the owner gives it up, and SHALL NOT let two assistants do the same scheduled work.

#### Scenario: Going back
- **WHEN** the owner returns to the previous assistant within 30 days
- **THEN** its conversation and setup are there as he left them, without a new sign-in

#### Scenario: Job taken over
- **WHEN** a scheduled job is started in the new assistant
- **THEN** it is off in the previous one

### Requirement: Unmodified, and updates are tried first
The installation SHALL be a released version of Pots without changes to its files, and SHALL stay on that exact version until a newer one has passed the tests on a copy.

#### Scenario: Update breaks something
- **WHEN** a test fails on the copy
- **THEN** the running assistant is not changed
