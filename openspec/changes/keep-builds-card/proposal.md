# keep-builds-card

## Why

The Builds card hides when nothing is building or ready, so on 2026-12-28 the owner took an empty line for a broken one.
He also cannot see which chats have work that never reached `main`. He agreed to keep the card there.

## What Changes

- The card stays while the Mac knows a build of a project. With nothing in line it is one folded line with the last build.
- It lists work that is not on `main` yet, by chat.
- The build script records the build number.

## Out of scope

Builds of projects other than pi-android: their scripts do not report to the line yet.
