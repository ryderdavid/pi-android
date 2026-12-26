## Context

`pi-goal-loop` 0.2.7 saves the goal as a `custom` entry named `goal` (`condition, turns, maxTurns, cost, maxCost, since, maxTime, warned`, or null) whenever it is set, after every run and after every check. What it says is a `custom_message` named `goal` with `details.kind` `set`, `continue`, `met` or `stopped`. Both already reach the phone's transcript. Its widget is one terminal line.

## Goals / Non-Goals

Goal: see at a glance whether the goal is being worked on, waits or needs the owner, and act on it without a terminal.

Non-goals: changing the extension, its checks or their price, keeping the counts when a goal is edited, and the cost of the check that passes, which the extension does not save.

## Decisions

- D1 `GoalRules` turns the saved entries and messages into what is drawn. It is plain Kotlin and the only place that knows the extension's wording. A message it does not recognise keeps the ordinary extension card
- D2 `goal.get` returns the goal records of the active branch since the goal was last set, in the shape the session file has, and the extension's current line. The phone asks once for every chat it connects to, shortly after the first screen, and again when a goal record arrives. It cannot wait for a sign of a goal: a phone that joins a running chat is not sent the extension's line again, which is why a paused goal used to vanish from the screen after reconnecting. Without the command (an older Mac service) the loaded part of the chat is used; with no record there either, the terminal line stays
- D3 The cost is saved only between runs, so the running cost is read from the end of the extension's line, as is "checking". Nothing else depends on the terminal text
- D4 The price of a check is the difference between the two saves around it
- D5 Paused is the last thing the extension said while the goal is still set and Pi is idle. This survives a reload, after which the widget no longer says so
- D6 Actions are the extension's own commands: `/goal clear`, `/goal [limits] text`, and an ordinary message to carry on. Editing starts the counts again, and the form says so. Carry on is sent once: the buttons go away with the tap and come back only if Pi has not started after a few seconds
- D7 The extension always stops after its check limit, also with a cost or time limit, so the form says "also". A limit other than the offered ones is offered as well when editing
- D8 `/goal` with text works as before. Only the bare command of an extension opens the sheet

## Component inventory

| Element | Built from |
| --- | --- |
| Line above the message box | `piInteractiveSurface` with `PiShapes`, `PiIcon`, `PiType`; the margins of the other dock rows |
| Sheet and form | `PiSheet`, `StudioCanvasHeader`, `PiDivider`, `PiTextField`, `PiSegmentedControl`, as the side chat |
| Buttons | `PiPrimaryButton`, `PiSecondaryButton`, `PiTextAction` |
| Cards in the chat | `PiCard` inside `BlockColumn`, as other transcript blocks |
| Icons | `PiIcons`; a target is added there |

## Risks

- The wording of the extension can change with an update. Then a card shows the whole message under its title, and the ordinary card is used when the kind is unknown
