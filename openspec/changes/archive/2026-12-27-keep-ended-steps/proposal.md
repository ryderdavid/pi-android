# Keep steps that end while a chat is loading

## Why

When a chat opens during a turn, its rows are built from the Mac's answer while events go on arriving. A step that ends in between reached only the rows being replaced. Its card then stays on "running" until the turn ends (`pia-2x0`).

## What changes

The app remembers the steps that ended in the current turn. When new rows still show one of them as running, its known end is put in.

## Impact

`TranscriptReducer`, `PiEngineSession`. No change to the daemon or to what is sent.
