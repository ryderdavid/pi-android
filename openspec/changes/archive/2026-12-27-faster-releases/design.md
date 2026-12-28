## Decisions

### D1. A workflow of its own
`tawcroot` and `apk` move unchanged from `ci.yml` to `apk.yml`; `apk` needs the file that `tawcroot` makes. A first job decides whether there is anything to do:

- by night: if `main` has a commit that no successful run has built
- on a push that touches Gradle files, R8 rules, the manifest, the pinned runtime or its scripts. A new version number alone does not count
- by hand: always

The release workflow for tags keeps its own build.

### D2. What is lost
An APK that only fails to build with R8 or on a clean checkout is found by the signed build on the Mac, which uses R8 too, or by night. Before, CI found it within 11 minutes.

### D3. Nobody waits, but nobody misses a failure
`tools/ci-status.sh` prints the last finished run of both workflows on `main` and fails if one failed. The signed build runs it first and goes on either way. `watch-ci.sh` stays for the cases in which waiting is the point, such as a change of CI itself.

### D4. `[skip ci]`
GitHub looks at the newest commit of a push. A commit without code may say `[skip ci]` only when the code before it was pushed on its own, or that code is never checked.
