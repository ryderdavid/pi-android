# Goldens

How every screen of the finished app looks, and which code draws it. This is the visual spec: a mock starts from the golden of the
screen it changes, and a build that was not meant to change a screen has to look like its golden.

One golden is `<area>/<name>`:

- `<name>.light.1.webp`, `<name>.dark.1.webp`, and so on: the screen on the reference phone, page by page to its end. The pictures are lossless.
- `<name>.json`: the release and commit it was taken from, the screens and sheets in it (`draws`), every source file that drew it with its
  hash (`code`), and where each named part stands on each page, in dp from the corner of the screen (`light`, `dark`: name, x, y, width, height).

The reference phone is the Galaxy A35 with its usual display settings: 384 by 832 dp, text at 100 %. Everything in the goldens is invented,
and neutral icons stand in for the crew's figures, because this repository is public.

    node tools/goldens.mjs status         what has a golden, and which screen of the code has none
    node tools/goldens.mjs stale          the goldens whose code has changed since they were taken
    node tools/goldens.mjs check stale    takes those again and says where they look different
    node tools/goldens.mjs record <what>  takes them and keeps them: the new golden

The area `unfolded` shows the screens that are laid out differently on an unfolded phone. The reference phone takes them with its display set to
870 by 657 dp; the height of the bars is that of the reference phone. The coding screens belong to a practice Mac, as in daily use;
`coding/sessions-phone` and `chat/phone` show the app without one.

**Changing a screen.** Look at its golden first. When the work is done, `stale` names every screen that the change reaches, also through shared
parts, and `check` says which of them look different. A difference that the owner has not approved is a mistake in the build. After a release
with an approved change, `record` those screens. `record` refuses code that is not a release.

**A new screen or sheet** gets an entry in `app/src/androidTest/kotlin/app/pi/goldens/` (listed in `Book.kt`), or a line in `missing.json`
with the reason. `status` fails until it has one of the two.

`check` compares pixels without the system's bars, with a little room for antialiasing, and the place of each named part to 1 dp.
