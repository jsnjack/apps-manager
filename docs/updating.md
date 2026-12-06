# How App Manager checks and installs

## Checking

`Updater.check` asks GitHub's API for the `apps` release of
`jsnjack/android-apps` without a token. It sends the ETag of the last
listing, so an unchanged release answers 304, which does not count against
the limit of 60 requests an hour per IP address. The listing is stored in
SharedPreferences and the screen is built from it, so the list shows without
the network.

`parseRelease` keeps only assets whose name ends in `.apk` and uses letters,
digits, `.`, `_` and `-`, whose download link is exactly the apps release's
link for that name, and whose size is between 1 byte and 200 MB. A listing
that does not parse is an error and leaves the stored one in place.

Each asset's label is its version (`make publish-apk` sets it from monova).
`stateOf` compares it with the installed `versionName`: older is an update,
equal is up to date, newer (a local build) is left alone, and an unreadable
version on either side offers nothing.

Which package an asset installs comes from `BUILT_IN_APPS` in
`core/Catalog.kt`. A file that is not listed shows with a name made from the
file name and no package, so it always offers **Install**; installing it
stores its package and label (`Settings.learn`). The manifest's `<queries>`
names the built-in packages and every app with a launcher activity; an app
learned at install time without a launcher activity always shows as not
installed.

## Background checks

`CheckWorker` runs every 6 hours on an unmetered network (WorkManager,
scheduled with `KEEP` at every app start). With automatic installs on, it
installs every update; otherwise it posts one notification. A failed check
waits for the next period.

One UI holds back WorkManager for apps under battery optimisation and for
apps it puts to sleep. The screen asks for the battery exemption, and when
the last check is more than a day old it says so and opens the app's settings.

## Installing

`Updater.install` runs one install at a time:

1. Download the APK into `cacheDir/apks/`, through a `.part` file, refusing
   more than 200 MB.
2. Read it with `getPackageArchiveInfo`. Refuse it unless every signer is the
   app key (`APP_CERT_SHA256`), the package is the one expected, and the
   version is the asset's label.
3. Copy it into a `PackageInstaller` session and commit. The APK file is
   deleted once the session holds the bytes.

The session sets `USER_ACTION_NOT_REQUIRED`. Android then installs without a
prompt only when all of these hold:

- App Manager is the installer of record of the installed version, or is
  updating itself.
- App Manager declares `UPDATE_PACKAGES_WITHOUT_USER_ACTION` (a normal
  permission, granted at install). Without it Android ignores the setting.
  The running App Manager must hold it, so 0.2.1, the first version that
  declares it, asked once more when it replaced 0.2.0.
- The app targets API 34 or higher on Android 16, and 35 or higher on
  Android 17; Android raises this every year. DeskLink targets 35.

Otherwise the result is `STATUS_PENDING_USER_ACTION` with a confirmation
screen: `InstallResultReceiver` passes it to the updater, which shows it at
once while the screen is open and otherwise posts a notification that opens
it. So each app installed by the browser asks once; after that App Manager is
its installer of record. `ManifestTest` fails if the permission is removed.

The session also sets `PACKAGE_SOURCE_STORE`. Android 13 and later lock
"restricted settings", such as DeskLink's accessibility service, for apps
installed from downloaded or local files, not for apps from a store.

"Update all" installs the manager itself last, because installing it ends
the app's process.

## Uninstalling

A row's ⋮ menu calls `PackageInstaller.uninstall`, with the
`REQUEST_DELETE_PACKAGES` permission (normal). Only system apps holding
`DELETE_PACKAGES` and device-owner apps can uninstall without the user, so
Android always answers `STATUS_PENDING_USER_ACTION` with its own question,
which the screen shows. The result comes back to `InstallResultReceiver` with the
action `UNINSTALL_RESULT`, which keeps it apart from install sessions'
results. After an uninstall, the row offers Install again; that install asks
once, as every first install does.

## Google's developer verification (2027)

From 2027, Google-certified devices refuse to install or update apps whose
signing key is not registered with Google, whichever app installs them. These
apps stay unregistered, so each device needs Android's one-time "advanced
flow" before then. With it on, App Manager works as before; whether
background updates of unregistered apps still install without a prompt is
not known yet. `adb install` stays exempt.

## Tested

`make check` (JVM tests, lint) and the signed release APK, and on a Galaxy
Tab S9 (SM-X710, One UI 8.5, Android 16) on 2026-12-06 with the 0.1.0
release build installed over adb, which still had the plain list that the
dashboard (docs/screen.md) replaced:

- The release listing, the list with installed versions and icons, and the
  setup cards.
- Updating Weather Widget 0.55.0 → 0.59.8, which the browser had installed:
  Android first asked to allow App Manager to install apps, then Play
  Protect showed its scan and Install, and the update installed. App Manager
  became its installer of record, with package source "store"
  (`packageSource=2` in `dumpsys package`).
- Installing StreamBox 0.40.0 the same way.
- The dashboard (docs/screen.md), installed over it later that day: in
  landscape it shows two columns, the ring (3 of 6 current), the latest check
  under Recent, the battery banner, and the rows with bundled icons, status
  dots and version lines.
- The self-update from the install page, 0.1.0 → 0.2.0, with **Update** on
  App Manager's own row: the APK reached the installer and App Manager came
  back on its screen as 0.2.0, its own installer of record. Android asked
  first (its confirmation, then Play Protect), because App Manager did not
  declare `UPDATE_PACKAGES_WITHOUT_USER_ACTION`; 0.2.1 adds it.
- The self-update 0.2.0 → 0.2.1 on 2026-12-07: Android asked once more, as
  expected; afterwards `dumpsys package` lists
  `UPDATE_PACKAGES_WITHOUT_USER_ACTION: granted=true`.

Not yet tested: an update without a prompt (from 0.2.1 on, with a new release
of an app that App Manager installed), uninstalling, the battery exemption card,
background checks after the first, the dashboard in portrait and on a phone,
Retry, and the Galaxy A56. The first test found the first background check
installing updates right when the app was first opened; the check now starts
6 hours after scheduling.
