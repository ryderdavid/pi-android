## 1. Prompt (pia-326)
- [x] 1.1 Shared progress report section in both prompts; exceptions to the plain-text rules
- [x] 1.2 Regenerate the on-device prompt and host bundle

## 2. Tests
- [x] 2.1 Daemon tests: the section is in both prompts, the example is wired and small
- [x] 2.2 Golden gallery: the three states pass the app's parser and render on the A35
- [x] 2.3 Trigger eval: progress prompts, bulb on and off, and no Proceed when finished
- [x] 2.4 `ProgressReportLiveTest` on the A35 against `idea-lab.ts`: a real tap on Proceed starts the step once

## 3. Finish
- [x] 3.1 Daemon, protocol and sdk-host tests; static guards; commit and push; CI
- [x] 3.2 Daemon release and rollout
