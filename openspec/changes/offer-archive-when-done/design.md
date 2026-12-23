## Decisions

### D1. A button, not an automatic call
`archive_chat` may be called only when the owner asks. The tap is the request, and the tool still asks for approval.

### D2. An `archive` prompt option
The daemon sets it when it registers `archive_chat`. The on-device prompt leaves it out and keeps the steps alone, so it never offers a tool it lacks.

### D3. Only when all of the work is done
Finishing one of several steps, answering a question, or work waiting on the owner does not bring the offer. Once declined or ignored, it is not repeated until more work is finished.

## Risks

- [Offered too often] → eval with quick questions and unfinished work.

## Results

Claude Sonnet 5.6, final wording, 2026-12-23: the offer appeared in 24 of 24 answers that finished the last step and 6 of 6 finished reports, and never in 18 reports with work left or waiting, or in 26 quick-question and coding trials. A `chat.archive` action made the model call `archive_chat`.
