# background-jobs Specification

## Purpose

TBD - created by archiving change jobs-card. Update Purpose after archive.

## Requirements

### Requirement: What runs is seen above the message box
While a chat has a job, the app SHALL show its name, its step or newest line, and its time in one line for each job. State MUST NOT be shown by colour alone.

#### Scenario: Second of four steps
- **WHEN** a job has announced 2/4
- **THEN** the line says "Step 2 of 4" with the step's name, and one of four parts of the ring is filled

#### Scenario: It failed
- **WHEN** a job ends with an error
- **THEN** the line says so in words, until the owner has looked or three minutes have passed

### Requirement: Behind the line
A tap SHALL open the steps with their times, the newest output and a way to stop the job. Stopping one MUST NOT stop the chat.

#### Scenario: Stop
- **WHEN** the owner presses Stop job
- **THEN** that job ends and the chat goes on
