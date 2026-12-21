# Code folder setting in the phone app

## Why

Moving the code to another drive broke session opening, and fixing it meant editing config and session files by hand on the computer.

## What Changes

Show the computer's code folder in Pi Studio settings and let the owner change it safely, keeping older sessions openable.

## Impact

Daemon gains a code folder control route and old-path matching. The Android Studio settings screen, next to the Scratch folder, gains the setting.
