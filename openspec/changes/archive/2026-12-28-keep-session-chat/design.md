# Design

## Decision

`adoptOlder()` compares the chat IDs in the file names, as `of()` does, because a chat file can move. Two known and different IDs mean another chat: its state and report are not this session's either, so nothing of the entry is taken over. A record without a file still takes the one it is given.

An entry that is wrong before this daemon has a record cannot be recognised.
