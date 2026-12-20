# App Manager

App Manager installs and updates the apps from the install page
https://jsnjack.github.io/android-apps/ on a phone or tablet. It reads the
`apps` release of `jsnjack/android-apps`, where each app's `make release`
puts its APK, and installs what is missing or out of date. Updates install
in the background, so an app's new release reaches the devices without
opening the page.

## Using it

1. Install App Manager once from the install page, as the other apps.
2. Open it and allow what it asks for: installing apps, notifications, and
   unrestricted battery use. One UI stops background checks of apps whose
   battery use is optimised.
3. Tap **Update** or **Update all**. For each app that the browser installed,
   Android asks once to confirm; after that, App Manager updates the app
   without asking.

The screen is a dashboard. A ring shows how many apps are current, have an
update, or are not installed, and **Recent** lists what App Manager found,
installed and updated, including what it installed in the background. Below
or beside them, each APK on the release has a row with its installed and
released versions, size and age. **Install** installs an app that is not on
the device, **Update** installs a newer release, **Retry** repeats a failed
install, and **Open** starts an installed app. The ⋮ menu of an installed
app has **Uninstall**, which Android confirms. An APK that is not one of the
known apps shows with a name made from its file name; App Manager learns its
package when it installs it.

App Manager checks the release every 6 hours on Wi-Fi and when it is opened
(at most every 15 minutes). With **Install updates automatically** on, the
default, a background check installs the updates; with it off, a notification
lists them. Opening the app updates nothing by itself.

Every APK must be signed with the personal app key (certificate SHA-256
`53d59ccc…6613ebf`); App Manager refuses any other APK, even for a first
install. It also refuses an APK whose package or version differs from what
the release says.

Requirements: Android 13 or later. On Samsung devices, Auto Blocker
(Settings, Security and privacy) must be off, as for any install outside the
Galaxy Store and Play.

## Building

Prerequisites, shared with the other apps: a Java runtime to start Gradle,
the Android SDK with platform 37.0 and build tools 37.0.0 (`ANDROID_HOME`
or `sdk.dir` in the ignored `local.properties`), and `monova` for version
numbers. Gradle downloads JDK 25 itself.

```bash
make build        # bin/apps-manager.apk, the debug build
make check        # build, JVM tests, Android lint, AGENTS.md size
make install      # adb install -r bin/apps-manager.apk
make logs         # adb logcat -s AppManager
make release-apk  # bin/release/apps-manager.apk, minified and signed with the app key
make icons        # the install page's icons as PNGs in res/drawable-nodpi (needs ImageMagick)
```

The committed `*.lockfile`s pin every library and Gradle plugin, transitive
ones included, and the build fails when a resolved version differs from
them. After changing a dependency or the toolchain, run `make lock` and
commit the lockfiles with the change.

The version comes from `monova` and the `M`/`m`/`p` commit prefixes, and is
passed to Gradle as `-PappVersion`; the version code is
`major*1,000,000 + minor*1,000 + patch`. Without commits it is 0.0.1.

## Releases

`make release` publishes the pushed `master` commit: it refuses a dirty tree
or an unpushed commit, runs `make check`, builds and signs the release APK,
uploads it to the GitHub release `v<monova version>` of `jsnjack/apps-manager`
with `grm`, and then puts it on the install page as `apps-manager.apk`
(`make publish-apk`, which retries that step). App Manager updates itself
from there like any other app.
