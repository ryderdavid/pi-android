# A library of graphics he liked, and a designer that learns from it

## Why
Pages that Research writes in one go are uneven. On build 163 the owner called an astronomy forecast "crap", and of three redesigned ones he wanted "none of them", while the canal lock, the orchestra and the Social Security page were "spectacular". Rules alone did not close that gap. In trials on 2026-12-31 three things did: a strong model that does nothing but design, a look at its own page as the phone shows it, and the pages he had judged before, good and bad, with his own words.

## What changes
- Under a graphic stand two small thumbs. A tap is the whole verdict. One optional line asks what he liked or did not like, and closes by itself.
- The Mac keeps every judged graphic in a private library: the page, its question, his verdict and his words.
- Research no longer writes a page itself. It gives checked facts to a designer, which gets the rules and the fitting liked and disliked pages, makes two designs at once, and puts the better one right after looking at it.
- First in Research (pages, then charts and paintings), then in the other chats.

## Impact
- `pi-remote-daemon`: `graphics-library.ts`, `page-look.ts`, `page-designer.ts`, `research-pages.ts`, `research-route.ts`; new dependency `playwright-core` (uses the Chrome of this Mac, downloads none)
- App: `A2uiPage.kt`, a shared strip under graphics
- An app without this change shows no thumbs; a Mac without it answers the calls with an error, and the thumbs stay away

## Not in this change
Training a model. Judging graphics that he did not judge. Showing the library as a screen of its own.
