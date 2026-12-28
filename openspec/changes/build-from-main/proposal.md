# build-from-main

## Why

On 2026-12-28 the owner saw one coding session reported as failed over and over although it was working, and tapping a
session said "Still loading the projects on your computer" and kept saying it.

- The fix for the first was on `main` at 9:21 and missed five daemon rollouts. Releases were made on branches from the
  release before them, and the line of builds only asks for that release, never for `main`.
- 28 daemons without a single chat were still running. The old ones took newer sessions for dead, and each question
  about live sessions went through all of them: 1.7 seconds, 0.12 after they were stopped by hand.
- The app asks for the list of projects once when Sessions opens. When that fails it never asks again.

The owner decided: finished, green work goes onto `main` right away, and each build takes all of `main`.

## What Changes

- `ready` and `join` need the work to be on `main`; the signed build and the daemon rollout need exactly the latest `main`.
- What waits in line counts with what `main` has when it is built.
- A rollout stops the daemons that have become empty.
- Sessions of the assistant begin at the latest `main` on the remote and land their finished work. With text from outside
  they still ask first. The result says what is not on `main`.
- The app keeps the last list of projects and asks again until it has one.

The rule itself is for all of Pi: `add-mainline` in `~/Code/pi-studio-extensions` (package `pi-mainline`, tool `land`).

## Out of scope

- One card for the notices of coding sessions (its own chat has that plan).
- New drawing in the Builds card; only the line beside its button changes.
