# Proposal

## Why

While a chat works, the message box shows Steer and Follow-up instead of Send. Another app that looks for the button named "Send", such as the owner's voice keyboard, finds none and cannot send what was dictated.

## What Changes

- While a chat works and there is something to send, Steer is the button named "Send" for accessibility services. Its action is still described as "Steer".
- Look, words on screen and behaviour of Steer, Follow-up and Stop stay as they are.

## Capabilities

### Modified Capabilities

- `ui-consistency`: "Send and Stop can be found by name" also covers a chat that is working.

## Impact

`ui/screens/ChatComposer.kt` and one instrumented test.
