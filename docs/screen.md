# The screen

App Manager has one screen, a dashboard: look C of
[prototypes.html](prototypes.html). In a window 840 dp wide or more (a
tablet in landscape) the summary sits in a column on the left and the apps
on the right. Narrower windows (a phone, a tablet in portrait) have one
column, at most 760 dp wide, with the recent activity below the apps.

- **Header**: when the release was last checked (or why the check failed),
  **Check now**, and **Update all** while there are updates.
- **Setup banners**: allow installs, allow background use (the battery
  exemption), and, when the last check is more than a day old, open the app
  settings to set battery use to Unrestricted.
- **Summary**: a ring of the apps that are current (green), have an update
  (blue) and are not installed (grey), from `core/Summary.kt`.
- **Recent**: what App Manager found, installed, updated or failed to
  install, newest first, with "in the background" for installs that ran while
  the screen was closed, and one line for the latest check.
- **Apps**: one row per APK on the release, with a dot in the ring's colour
  for its state, the version line ("0.55.0 → 0.59.8 · 3.7 MB · 2 days ago")
  and its action: Update, Install, Open or Retry. While an APK downloads, a
  ring around its icon shows the percentage. An installed app's row ends in a
  ⋮ menu with **Uninstall** (docs/updating.md); App Manager's own row has
  none.
- **Install updates automatically**: the switch for background installs.

## Activity log

`Updater` records events in `Settings` (key `events`) as JSON, newest first,
at most 50 (`core/Activity.kt`):

- **Found**: after a check, for each update of an installed app, unless the
  log already has that app and version as found, installed or updated. So a
  version is found once, however often the check runs; uninstalls and
  failures do not count.
- **Installed** or **Updated**: from the install result; "updated" when a
  version was installed before. `background` is true when the screen was
  closed.
- **Failed**: the install result's message.
- **Uninstalled**, or a failed uninstall with its message. Cancelling
  Android's question records nothing.

The age in a row is the time the APK was uploaded to the release
(`updated_at` of the asset).

## Icons

The install page's SVG icons are bundled as 192 px PNGs in
`res/drawable-nodpi/app_icon_*.png`, made by `make icons` from
`../android-apps/icons` (ImageMagick). `ui/AppIcon.kt` maps release file
names to them. An app without a bundled icon shows its installed icon, and
otherwise its first letter on the brand colour.

A new app on the install page needs its name in `ICON_APPS` in the Makefile,
`make icons`, and an entry in `BUNDLED_ICONS`; without them it still works,
with the fallback icon.

## Colours

The theme uses fixed brand colours (`res/values/colors.xml` and
`res/values-night/colors.xml`), not Material You's wallpaper colours,
because the ring, its legend and the row dots must keep the same meaning on
every device. Green (`am_ok`) is current, blue (`am_brand`) is an update or
an install in progress, and grey (`am_missing`) is not installed.
