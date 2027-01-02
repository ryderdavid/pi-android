# Design

1. **Trigger.** All sessions land from this Mac and share its Git refs, so `origin/main` here moves the moment something lands. It is looked at every 3 seconds, and fetched every minute for pushes from elsewhere.
2. **What goes out.** The files between what is live and `main`. App: everything in the APK. Service: what `release.sh` copies. The newest `studio-N` tag and the last rollout say what is live.
3. **One at a time, the newest.** While one release runs, later landings wait and go out together after it.
4. **App first, then the service**, as in the releases by hand: an older app may not know what a newer service sends. If the app fails, the service waits too when the same landing changed both.
5. **Before the Fold.** The signed app is started once on the A35. If it ends within 12 seconds, it is not installed: a broken app would take away the very tool with which it gets repaired. Without the A35, or while a test is running there, this is left out and said.
6. **On the Fold.** Installing closes the app. If Pi is open with the keyboard up, it waits until the keyboard is gone, at most 3 minutes. If the phone is away, the newest app waits for it.
7. **Number.** The last one plus one, given to Gradle. Android refuses a lower number, so going back is a new build as well.
8. **Failure.** Tried once more, then left until something new lands. `deploy.mjs wait` tells the chat that landed it, which mends it.
9. **Going back.** `git revert` and land. For the service alone also `deploy.mjs back`, in seconds, because its releases are kept; it holds until the service changes again.
