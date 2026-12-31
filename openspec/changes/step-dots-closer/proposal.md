## Why
Since the working line lost its border (`bare-working-line`), only spacing ties the step dots to it. They stand 15.5 dp below the line, because they are centred in the 22 dp row reserved for the chips of the finished run, and look like a row of their own.

## What Changes
- The step dots of a running line, with the count of hidden ones before them, stand 8 dp higher, 7.5 dp below the line.
- The row keeps its height, so nothing below moves when the run ends.

## Impact
- Specs: `chat-activity`
- Code: `ActivityGroupBlock.kt`
- Issue: pia-lqoe
