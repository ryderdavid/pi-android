# Tasks

## 1. The daemon
- [x] 1.1 A request carries `state` and `looks`, an answer may echo `state` (D3). Verify that a wrong state is refused as no card.
- [x] 1.2 The drawing client's socket, asked before the phones, `by` in the answer (D2). Verify with a client that answers twice, with nonsense, and beside a phone.
- [x] 1.3 The designer of the crew may ask, nobody else (D4). Verify with two specialists.

## 2. The app
- [x] 2.1 `ElementStudio.draw` takes a state and looks; Tabs and Fold start from it; the answer echoes it (D3). Verify on the emulator with a card of two tabs and a Fold.
- [x] 2.2 `CardDrawerActivity`, debug only (D5). Verify that a release build does not contain it.

## 3. On the Mac
- [x] 3.1 `tools/card-drawer.sh`: AVD, emulator, install, open (D5). Verify from nothing and with the emulator already running.
- [x] 3.2 With a throwaway daemon and the emulator: a card in three states arrives as six pictures in under 30 s.
- [x] 3.3 The launchd job `com.pi.card-drawer`, started through Studio Launcher (the owner's yes, 2026-12-30); stopping the emulator once showed that the job brings it back.
