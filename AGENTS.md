# AGENTS.md

> See [AGENTS.universal.md](./AGENTS.universal.md) and [AGENTS.android.md](./AGENTS.android.md) for shared conventions.
> Refresh: `make standards`

---

## Overview

App Manager (`io.github.jsnjack.apps`) installs and updates the personal
apps on a phone or tablet. It reads the `apps` release of
`jsnjack/android-apps` (the install page's APKs, each labelled with its
version), compares each with the installed version, and installs missing or
newer APKs through `PackageInstaller`, in the background every 6 hours or
from its one screen. It refuses any APK not signed with the personal app key.
It is the alternative to Obtainium chosen to stay independent of third-party
installers and of Google's developer registration.

---

## Where the details are

| Working on | Read |
|---|---|
| checking the release, the catalog, background checks, the install session, confirmations, Samsung limits, developer verification, what is tested | [docs/updating.md](docs/updating.md) |
| the dashboard, the activity log, bundled icons (`make icons`), the colours | [docs/screen.md](docs/screen.md) |

---

## Architecture

```
app/src/main/java/io/github/jsnjack/apps/
  core/          plain Kotlin with JVM tests: Version, release parsing and its limits,
                 the catalog of known apps, AppState, the app key check, the summary
                 for the ring, the activity log
  net/           GitHubClient: the release listing (ETag, size limit) and APK downloads
  install/       ApkInstaller (inspect an APK, commit a PackageInstaller session, uninstall),
                 InstallResultReceiver (install and uninstall results)
  update/        Updater (state flows, check, install, install results, activity), CheckWorker
  store/         Settings: stored listing, ETag, check times, automatic installs, learned apps,
                 activity log
  ui/            AppsScreen (dashboard: ring, recent activity, app rows, setup banners),
                 AppIcon (bundled icons), the brand-colour theme
  AppsApplication.kt  wires Settings, Notifier and Updater; schedules CheckWorker
  Notifier.kt    the "needs your tap" and "installed" notification channels
```

The screen and the background check share the one `Updater` in
`AppsApplication`. Install results arrive at `InstallResultReceiver`, which
calls back into the updater.

---

## Build & Run

```bash
make check        # debug build, JVM tests, Android lint, AGENTS.md size
make build        # bin/apps-manager.apk
make test         # JVM tests only
make lock         # rewrite the Gradle lockfiles after a dependency or toolchain change
make install      # adb install -r bin/apps-manager.apk
make logs         # adb logcat -s AppManager
make release-apk  # bin/release/apps-manager.apk, signed and checked against APP_CERT_SHA256
make release      # check, release APK, GitHub release v<monova>, install page
make publish-apk  # put the release APK on the install page again
```

Toolchain and signing as in AGENTS.android.md: Gradle 9.8.1, AGP 9.4.1,
Kotlin 2.4.21, compile and target SDK 37, minimum SDK 33 (Android 13, for the
typed PackageManager flags and the package source of install sessions). The
logcat tag is `AppManager` (`LOG_TAG`).

---

## Design Decisions

- **The release is the source of truth.** No manifest file: names and
  packages of known apps live in `BUILT_IN_APPS`, and an unknown APK is
  learned when it is installed. A new app needs no App Manager release, but
  adding it to `BUILT_IN_APPS` and `<queries>` shows its installed state
  before the first install.
- **Pinned to the app key.** Every signer must match `APP_CERT_SHA256`, also
  for first installs, where Android itself checks nothing.
- **No token.** The release is public and the API's ETag keeps checks cheap;
  private repositories' APKs reach the devices through this public release.
- **No Google registration.** Apps stay unregistered; devices use Android's
  advanced flow from 2027 (docs/updating.md).

---

## Gotchas

- An install needs the user's confirmation once per app that another
  installer (the browser) put on the device; after that, updates are silent
  only while the manifest declares `UPDATE_PACKAGES_WITHOUT_USER_ACTION`
  (`ManifestTest`) and the app targets a recent SDK (docs/updating.md).
- Installing the manager itself kills its process: "Update all" does it last.
- `Updater.install` deletes the APK as soon as the session holds it; the
  result arrives later through `InstallResultReceiver`.
- A debug build is version 0.0.1 unless monova has commits, so it cannot
  install over a released App Manager.
- Never uninstall an app or clear its data on a device to get past an install
  error (AGENTS.android.md).
- A new app on the install page gets its bundled icon from `ICON_APPS` in the
  Makefile, `make icons` and `BUNDLED_ICONS` in `ui/AppIcon.kt`.
