# Design

## D1. Ends of steps, matched by their call

The engine keeps the last 32 `tool_execution_end` events since the turn began. After it has built new rows and before it shows them, each remembered end whose call is still open there is folded in. A call that already has a result, or is not in the rows, is left alone, so it does not matter whether the end came before or after the Mac's answer.

Holding back every event and replaying it was not chosen. Events are handled a little after they are read, so one from before the answer can arrive after it, and replaying it would show a message twice.

## Limit

A whole message that ends in the same short moment is still missing until the chat is opened again. It has no ID to match, and it is not lost on the Mac.

## Component inventory

None: nothing is drawn.
