## ADDED Requirements

### Requirement: Approve with a fingerprint
Pi Studio SHALL show a request that needs approval and SHALL approve it only through Android's own biometric prompt.

#### Scenario: Approved
- **WHEN** the owner taps Approve and his fingerprint is accepted
- **THEN** the broker carries out exactly the request that was shown

#### Scenario: Prompt cancelled
- **WHEN** the owner cancels the prompt or the fingerprint is not accepted
- **THEN** nothing is approved and the request stays open

#### Scenario: Refused
- **WHEN** the owner taps Refuse
- **THEN** the agent is told that the owner refused, without a fingerprint

#### Scenario: No web page
- **WHEN** a request is approved
- **THEN** everything happened in Pi Studio and Android's prompt

### Requirement: Shows what will happen
The request SHALL name the agent, the service and the action, and SHALL show everything that will be sent.

#### Scenario: Sending mail
- **WHEN** an agent wants to send an email
- **THEN** all recipients, the subject, the names of attachments and the whole text can be read before approving

#### Scenario: Reading
- **WHEN** an agent asks to read a service
- **THEN** the owner can allow it for 15 minutes or until revoked

#### Scenario: Text that imitates the app
- **WHEN** the agent's text contains markup, links or words like "Approved"
- **THEN** it is shown as plain text in its own field

### Requirement: Approvals cannot be made without the phone
The broker SHALL accept an approval only with a valid signature from an enrolled phone for that request.

#### Scenario: Altered on the way
- **WHEN** the request, the chosen permission or the signature was changed between phone and broker
- **THEN** the approval is rejected

#### Scenario: Sent again
- **WHEN** an earlier approval is sent a second time
- **THEN** it has no effect

#### Scenario: State file edited
- **WHEN** a permission that no enrolled phone signed and that was not given on the Mac is found in the stored state
- **THEN** it is ignored and recorded

#### Scenario: Fingerprints changed
- **WHEN** a fingerprint is added on the phone
- **THEN** the phone must be enrolled again before it can approve

### Requirement: Enrol a phone
A phone SHALL be able to approve only after the owner confirmed its code on the Mac.

#### Scenario: Codes match
- **WHEN** the owner confirms on the Mac the code that the phone shows
- **THEN** the phone can approve requests

#### Scenario: Not confirmed
- **WHEN** ten minutes pass without confirmation
- **THEN** the enrolment is gone and the phone cannot approve

#### Scenario: Phone without a fingerprint
- **WHEN** the phone has no strong biometric or runs Android 10 or older
- **THEN** the app says what is missing and does not enrol

### Requirement: See and revoke permissions
Settings SHALL list each lasting permission with agent, service, kind, how it was given and last use, and SHALL let the owner revoke it.

#### Scenario: Revoke
- **WHEN** the owner revokes a permission
- **THEN** the agent's next request asks again

#### Scenario: Given on the Mac
- **WHEN** a read permission was given from the Mac's command line
- **THEN** it is listed as given on the Mac and can be revoked in the app

#### Scenario: Broker out of reach
- **WHEN** the broker does not answer
- **THEN** the section says so and shows no permission as active

### Requirement: Waiting requests
A request SHALL stay open for 30 minutes, and an agent SHALL be able to use an approval that came after it stopped waiting.

#### Scenario: Late approval
- **WHEN** the owner approves after the agent's call has returned, and the agent repeats the same call within ten minutes
- **THEN** the call succeeds without another request

#### Scenario: Expired
- **WHEN** 30 minutes pass without an answer
- **THEN** the request disappears and can no longer be approved

#### Scenario: Asked repeatedly
- **WHEN** an agent repeats the same call while a request is open
- **THEN** the owner still sees one request
