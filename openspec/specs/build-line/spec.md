# build-line Specification

## Purpose

What is being built, what waits, and what is not on `main` yet: visible on the phone, with every build made from the latest `main`.

## Requirements

### Requirement: Builds are made from main
The system SHALL build and roll out only the latest `main`.

#### Scenario: Something on main is missing
- **WHEN** a signed build or a rollout starts from a commit that lacks part of the latest `main`
- **THEN** it stops before building and says how many commits are missing

#### Scenario: Work that is not on main
- **WHEN** a build starts from a commit that `main` does not have, or a chat lists such work as ready
- **THEN** it is refused and told to land it first

#### Scenario: Main goes on
- **WHEN** work waits in line and more lands on `main`
- **THEN** the waiting build needs no merge and is shown without a warning

#### Scenario: The branch goes on
- **WHEN** a chat commits more on its branch after its work landed and joined
- **THEN** nobody behind it is held up

#### Scenario: Going back
- **WHEN** an earlier release is rolled out with `--older`
- **THEN** it is not refused

### Requirement: Unfinished work
The system SHALL list unmerged or uncommitted work in Changes, with one detail entry per identified change, unless already represented in the build line.

#### Scenario: Commits or changed files
- **WHEN** a worktree has unmerged commits or uncommitted files
- **THEN** its change shows what remains and a tap opens detail with its chats

#### Scenario: Landed
- **WHEN** all commits have landed including verified copies and no local edits remain
- **THEN** they no longer count as unmerged work

#### Scenario: No chat
- **WHEN** neither a change nor a chat is known
- **THEN** the branch or commit identifies the work and detail offers no broken chat link

### Requirement: Build controls follow the changes
Changes SHALL retain build history, queue order, warnings, repair requests and same-project build selection without relaxing latest-main or install permissions.

#### Scenario: Build two together
- **WHEN** the owner selects two eligible changes on main from one project and taps Build
- **THEN** one request joins the queue with both changes, explains that all of latest main is included and does not authorize installation or rollout

#### Scenario: Unavailable or failed
- **WHEN** the lead chat cannot receive the message or a build fails
- **THEN** the owner sees the reason and eligible changes are available again without duplicate queue entries

#### Scenario: Nothing in line
- **WHEN** a project has no pending build
- **THEN** its last known build and age are still accessible in Changes, even without full history from an older Mac

### Requirement: Order of builds
The system SHALL list builds by project with the first one out on top, each with its place and state

#### Scenario: Order of builds
- **WHEN** one build is running and two are waiting
- **THEN** the running build comes first and the others follow as #2 and #3

### Requirement: Missing work is visible
The system SHALL warn when a waiting build lacks the commits of a build ahead of it, or of the last build that went out

#### Scenario: Missing work is visible
- **WHEN** the second build lacks the first
- **THEN** its row names the missing build as a warning

#### Scenario: The build ahead has gone out
- **WHEN** the first build went out and the next one still lacks it
- **THEN** the warning stays

#### Scenario: Gone out together
- **WHEN** a build goes out that contains a waiting one
- **THEN** the waiting one leaves the line

### Requirement: The way to the originating chat
The system SHALL lead from a build in Changes to the chat it came from

#### Scenario: Open it
- **WHEN** the owner opens the change of a build whose chat is known, archived or not
- **THEN** its detail lists that chat and a tap opens it

### Requirement: Build without a chat
The system SHALL say that a build was started outside a chat

#### Scenario: Build without a chat
- **WHEN** a build is started from Terminal
- **THEN** its row reads Started outside a chat and offers no request to a chat

### Requirement: Ask for the missing work
The system SHALL send a request to the originating chat to add the missing build

#### Scenario: Ask for the missing work
- **WHEN** the owner taps Ask this chat to add it
- **THEN** that chat receives a message naming the missing build, and the button says that it was asked

### Requirement: Refuse an outdated release
The system SHALL refuse a release that lacks a build already shipped or ahead of it in line

#### Scenario: Refuse an outdated release
- **WHEN** the release script starts on such a commit
- **THEN** it stops before building and names what is missing

### Requirement: Interrupted builds
The system SHALL remove a running build from the line when its process is gone or it fails

#### Scenario: Interrupted builds
- **WHEN** a build is killed before it reports its end
- **THEN** it is no longer shown as building

### Requirement: Ready work
The system SHALL show finished work that is in no build in Changes, and say whether it is on main or still has to be merged

#### Scenario: Ready work
- **WHEN** a chat says that its work is finished
- **THEN** its change says Ready to build and can be ticked

#### Scenario: Not yet merged
- **WHEN** its branch has commits that main lacks
- **THEN** its change says that it is not on main and how many commits, and cannot be ticked

### Requirement: Send as one build
The system SHALL give ticked work one place at the end of the line and ask one of its chats to build it from main

#### Scenario: Two together
- **WHEN** the owner ticks two entries and taps Build these 2
- **THEN** one build with both names joins the line, one chat receives one message naming both, and neither can be ticked again

#### Scenario: The message cannot be delivered
- **WHEN** the chat cannot take the message
- **THEN** the line is as before, the work is still listed, and the owner is told

#### Scenario: Installing
- **WHEN** the chat receives the message
- **THEN** it says that installing needs another yes

### Requirement: Merging in line
The system SHALL show a sent build that is still taking in the builds ahead of it as merging, not as a warning, while its chat is working

#### Scenario: Merging
- **WHEN** a sent build lacks a build ahead of it and its chat is working
- **THEN** its row says Merging, and once the chat stops without adding it the warning appears

### Requirement: Work that went out
The system SHALL remove ready work once a build with it went out, and list it again if that build fails or leaves the line

#### Scenario: Gone out
- **WHEN** a build that was sent with it goes out, even from a branch with copied commits
- **THEN** it is no longer listed

#### Scenario: The build failed
- **WHEN** that build fails
- **THEN** the work is listed as ready again

### Requirement: Found work
The system SHALL list work that is in no build without its chat having said so

#### Scenario: On main
- **WHEN** main has commits of an effort that no build has
- **THEN** it is listed once as ready, under its plan's title

#### Scenario: Only the release left
- **WHEN** a branch's plan has only release steps open and nothing is uncommitted
- **THEN** the Mac takes it for finished, and its change says how many commits are not on main

#### Scenario: Nobody to tell
- **WHEN** no chat is known for work on main
- **THEN** it is listed without a tick and goes out with the next build

#### Scenario: Nothing for a build
- **WHEN** commits touch only plans, notes, boards or tests
- **THEN** they are not offered for a build

#### Scenario: Found work is sent
- **WHEN** the owner ticks found work and sends it
- **THEN** it joins the line and its chat is told, as with work that was announced
