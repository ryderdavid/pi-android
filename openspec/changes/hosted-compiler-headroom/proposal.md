## Why
Hosted Kotlin compilation exhausted the heap on main.

## What Changes
Allocate more memory to the hosted compiler only.

## Impact
Two CI jobs. No local or release behavior changes.
