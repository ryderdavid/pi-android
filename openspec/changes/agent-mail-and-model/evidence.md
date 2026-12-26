# Evidence

2026-12-25, on the Galaxy A35 with a debug build against `idea-lab.ts` (`LAB_AGENT=1`), unless something else is named.

| What | How |
|---|---|
| One reply, then the Mac | `AgentLiveTest.aCloudModelAnswersOneMessage_andTheMacTheNext`; 8 daemon tests, with a restart, a lost answer, an approval, a refusal and a failed switch back |
| Real models | A throwaway agent in the owner's Rakazo, removed afterwards: its runs were recorded with `claude-opus-5-6`, `gpt-6.2-astra` and Qwen4, and the agent was back on the Mac's model 0.1 s after each cloud reply. The first one answered a waiting question |
| Rakazo's calls | `npm run contract`, 19 of 19 against 0.41.0 |
| A lasting choice | `aLastingChoiceOnHisPage_showsACloudAndNoBar_andIsTakenBack`: set on his page, refused while the Mac is out of reach, no line, a cloud in the box, kept after a restart, taken back from the box |
| Mail card | `importantMail_eachIsDecided_theDraftCanBeChanged_andItStaysDecided` |
| The card from Qwen4 | A throwaway agent with his instructions and four invented mails: 0 of 4 usable at first, 11 of 12 with the final text. The other one was a plain answer. The mail had to be in the message: reading the real mailbox was not part of this test |
| Looks | Light, dark, text at 130 % and an unfolded window, compared with the board. Changes after looking: only the mail being answered stays while writing; the main button gets its own line when its words do not fit; the header stays small while the picker is open |

`withoutNetwork_theListStays_andTheMapCanBeTriedAgain` fails on this phone, as it did before this change: switching Wi-Fi off brings Android's settings to the front. The daemon test "project names and pi-chat detection" reads the real `~/Code` and fails on `main` too.

A freshly installed debug build shows Android's "App Compatibility" notice on the A35. It swallows Back, so every test that goes back fails until "Don't Show Again" is tapped. Release builds do not show it.
