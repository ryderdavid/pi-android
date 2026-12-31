# background-jobs Specification

## Purpose

How a chat shows work that runs apart from it: one line above the message box, the recent jobs behind it, and a quiet note where a job ended.

## Requirements

### Requirement: What runs is seen above the message box
While a chat has a job, the app SHALL show at most one line above the message box: the newest job that runs, else the newest result, with its name, its step or newest line, and its time. The number of further jobs SHALL stand beside it and open them. State MUST NOT be shown by colour alone.

#### Scenario: Second of four steps
- **WHEN** a job has announced 2/4
- **THEN** the line says "Step 2 of 4" with the step's name, and one of four parts of the ring is filled

#### Scenario: It failed
- **WHEN** the newest job ends with an error and none runs
- **THEN** the line says so in words, until the owner has looked or three minutes have passed

#### Scenario: Several have ended
- **WHEN** one job runs and three have ended, one of them with an error
- **THEN** one line shows the running job without the warning colour, and "+3" beside it opens all four, the failed one marked

### Requirement: Behind the line
A tap SHALL open the steps with their times, the newest output and a way to stop the job. Stopping one MUST NOT stop the chat.

#### Scenario: Stop
- **WHEN** the owner presses Stop job
- **THEN** that job ends and the chat goes on

### Requirement: A job's end is quiet in the conversation
The note that tells Pi of a job's end SHALL be one line with its time, name and outcome, and a tap SHALL open that job.

#### Scenario: It failed
- **WHEN** a job ends with an error
- **THEN** the conversation has one line such as "13:55 · Comparing prompts, failed", and none of Pi's instructions
