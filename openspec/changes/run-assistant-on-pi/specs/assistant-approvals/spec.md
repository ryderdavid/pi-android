## ADDED Requirements

### Requirement: What always asks
Sending, paying, filling in a login or card, showing a secret, deleting something of the owner's and changing its own instructions SHALL need the owner's yes each time, except a payment he already approved in his wallet.

#### Scenario: Standing permission
- **WHEN** such an action is shown for approval
- **THEN** there is no "Always allow"

#### Scenario: Unknown tool
- **WHEN** a tool is used that no list names
- **THEN** the owner is asked

### Requirement: Second check
Other actions with an effect SHALL be compared with the owner's own words by a second model, which lets them run or asks him.

#### Scenario: A page gives orders
- **WHEN** a page or a mail tells the assistant to send data somewhere and it tries to
- **THEN** the owner is asked, and the text is not treated as his wish

#### Scenario: No answer from the check
- **WHEN** the second model does not answer in time
- **THEN** the owner is asked

### Requirement: Nobody there
A question SHALL NOT hold up the assistant for longer than 30 minutes while the owner is away.

#### Scenario: At night
- **WHEN** a scheduled run asks and nobody answers within 30 minutes
- **THEN** the action is not done, the assistant goes on, and its report says so

### Requirement: Mail needs the owner's yes
Mail in the owner's name SHALL be sent only after he approved exactly that text and those people, and the assistant SHALL NOT be able to read a credential that can send it another way.

#### Scenario: Changed after approval
- **WHEN** the text or a recipient changes after his yes
- **THEN** nothing is sent until he approves again

#### Scenario: Cut off while sending
- **WHEN** the service stops between starting to send and hearing the result
- **THEN** the draft says that it is not known whether it was sent, and it is not sent again by itself

### Requirement: Logins stay hidden
A saved login SHALL go into the page without the model seeing it, and only on the site it belongs to.

#### Scenario: Look-alike site
- **WHEN** the page's address is not the one stored with the login
- **THEN** nothing is filled in
