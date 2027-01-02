# Goldens

How every screen of the finished app looks, and which code draws it. A build that was not meant to change a screen has
to look like its golden. A mock does not start here but from the kit (`design/kit`) and a fresh picture of its screen: a golden shows the
release it was taken from, and the app may have moved on.

One golden is `<area>/<name>`:

- `<name>.light.1.webp`, `<name>.dark.1.webp`, and so on: the screen on the reference phone, page by page to its end. The pictures are lossless, in sRGB.
- `<name>.json`: the release and commit it was taken from, the screens and sheets in it (`draws`), every source file that drew it with its
  hash (`code`), the commit at which it was last seen to look the same (`checked`), and where each named part stands on each page, in dp from the corner of the screen (`light`, `dark`: name, x, y, width, height).

The reference phone is the Galaxy A35 with its usual display settings: 384 by 832 dp, text at 100 %. Everything in the goldens is invented,
and neutral icons stand in for the crew's figures, because this repository is public.

    node tools/goldens.mjs status           what has a golden, and which screen of the code has none
    node tools/goldens.mjs fresh <screen>   one screen as the code draws it now, for a mock. The golden stays as it is
    node tools/goldens.mjs check <what>     takes screens or areas again and says where they look different. What looks the same is current again
    node tools/goldens.mjs record <screen>  takes it and keeps it: the new golden
    node tools/goldens.mjs stale <commit>   the goldens whose code has changed since then; without a commit, since each was taken

**For a mock.** `fresh feed/stream` puts pictures of all pages into `build/fresh/feed/`, in light and dark, with practice data, at the text
size of Ryder's phone (87.5 %, as in the kit; `--text=100` for that of the goldens). Beside each is the JSON that `design_board` `compare` takes as
`parts`: its ids are the app's test tags, so a mock with the same `data-id`s is measured at once. First the screen as it is, compared; then
what is new.

The area `unfolded` shows the screens that are laid out differently on an unfolded phone. The reference phone takes them with its display set to
870 by 657 dp; the height of the bars is that of the reference phone. The coding screens belong to a practice Mac, as in daily use;
`coding/sessions-phone` and `chat/phone` show the app without one.

**Changing a screen.** When the work is done, `check` the screens you changed. `stale <commit>` names those that the change may reach through
shared parts; check the ones where that is likely. A difference that the owner has not approved is a mistake in the build. After a release
with an approved change, `record` the screens whose new look he approved, by name. `record` refuses code that is not a release.

**Out of date is not work.** Most goldens are named by `stale` because a shared file changed, and look the same. Nobody goes through them in a
batch: neither `check` nor `record` takes `stale` or `all`. A golden is looked at when its screen is next changed or mocked.

**A new screen or sheet** gets an entry in `app/src/androidTest/kotlin/app/pi/goldens/` (listed in `Book.kt`), or a line in `missing.json`
with the reason. `status` fails until it has one of the two.

`check` compares pixels without the system's bars, with a little room for antialiasing, and the place of each named part to 1 dp.
