## ADDED Requirements

### Requirement: Always open
The assistant's chat SHALL be open while the Mac is on, without a phone or another chat, and SHALL NOT be ended to make room for others.

#### Scenario: Nobody connected
- **WHEN** a scheduled check is due and no phone is connected
- **THEN** the check runs

#### Scenario: Many chats
- **WHEN** the daemon needs room for another chat
- **THEN** it ends a different one

#### Scenario: It keeps dying
- **WHEN** its process ends several times in a row shortly after the start
- **THEN** the daemon stops trying and the owner is told

### Requirement: Continue after a cut
The assistant SHALL take up work that was cut off by itself, after looking at what was already done.

#### Scenario: Killed while working
- **WHEN** its process or the Mac stops in the middle of a task
- **THEN** after the restart it checks what was done, and finishes the task or says what it could not finish

#### Scenario: Stopped by the owner
- **WHEN** the owner had pressed Stop before the restart
- **THEN** the work is not taken up again

#### Scenario: Cut again and again
- **WHEN** the same work was cut off and taken up twice
- **THEN** it is not taken up a third time, and the owner is told

#### Scenario: Message just sent
- **WHEN** the process stops right after the owner's message arrived
- **THEN** the message is acted on once

### Requirement: Kept to its own computer
Commands and files of the assistant SHALL be in its own computer, and it SHALL NOT reach the Mac or the home network except through the tools listed for it.

#### Scenario: Computer switched off
- **WHEN** the assistant runs a command while its computer is not reachable
- **THEN** the command fails and nothing runs on the Mac

#### Scenario: A device at home
- **WHEN** a command, the browser or a web tool opens an address on the home network, also through a redirect
- **THEN** it is refused

#### Scenario: The home's own public address
- **WHEN** a command or the browser opens the public address of the owner's home
- **THEN** it is refused

#### Scenario: Protection missing
- **WHEN** the package that moves the tools into the computer did not load
- **THEN** the assistant has no shell or file tools, and no message or `!` is accepted

#### Scenario: Package for coding chats
- **WHEN** the owner installs a package for his coding chats
- **THEN** the assistant does not get it

### Requirement: Checks that stay quiet
A scheduled check with a source SHALL look outside the conversation and SHALL start a turn only when something new meets the owner's rule.

#### Scenario: Nothing new
- **WHEN** the check is due and there is no new unread mail
- **THEN** no model is asked, and neither a message nor a notice appears

#### Scenario: New, but not worth it
- **WHEN** only newsletters and receipts are new
- **THEN** neither a message nor a notice appears, and they are not looked at again

#### Scenario: A routine without a source finds no change
- **WHEN** such a routine runs in the assistant's chat and reports that nothing changed
- **THEN** his screen shows neither a message nor a notice about it, and an earlier unread notice stays

#### Scenario: Worth it
- **WHEN** a mail meets the owner's rule
- **THEN** the assistant reads it and tells the owner once

#### Scenario: Cut in between
- **WHEN** the process ends after the look and before the owner was told
- **THEN** the next look finds the mail again

#### Scenario: The source does not answer
- **WHEN** three looks in a row fail
- **THEN** the owner is told once, and the check goes on

#### Scenario: Chat cleared
- **WHEN** the owner clears the conversation
- **THEN** the check goes on in the new one

### Requirement: Replace the present agent completely
After the switch the assistant SHALL do everything the owner used the previous one for, and two agents SHALL NOT do the same scheduled work.

#### Scenario: Switched
- **WHEN** the switch is done
- **THEN** screen, purchases, mail, logins, notes and the scheduled check work without Rakazo running

#### Scenario: Going back
- **WHEN** the owner wants to return within 30 days
- **THEN** the previous agent can be started with its conversation and setup as he left it
