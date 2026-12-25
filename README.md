<h1 align="center">Wellbeing shim</h1>

<p align="center">
  Do Not Disturb and Bedtime sync between your phone and Pixel Watch, without Google's Digital Wellbeing.
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Android-15%2B-6EA8FE?logo=android&logoColor=white" alt="Android 15 or later">
  <img src="https://img.shields.io/badge/Root-optional-B9A8F0" alt="Root optional">
</p>

<p align="center">
  <img src="docs/images/hero.png" alt="Three screens: Android's Modes list with Bedtime on and synced with the watch, the shim with its Bedtime schedule, and the start time picker">
</p>

The Pixel Watch app only syncs Do Not Disturb and Bedtime when Digital Wellbeing is installed. Systems such as GrapheneOS don't include it, so the watch and phone go their own ways. This small app takes Digital Wellbeing's place, and the sync works again in both directions.

> [!NOTE]
> This is an independent project. It is not affiliated with Google, and an update to the Pixel Watch app could break it.

## What you get

- **Do Not Disturb** turned on or off on one device follows on the other.
- **Bedtime** does the same. On the phone it's an entry in **Settings → Modes**, which silences notifications like Do Not Disturb.
- **A Bedtime schedule** with a start, an end and the days it runs. If you turn Bedtime on or off by hand, that lasts until the next start or end.

It has none of Digital Wellbeing's other features, such as app timers, grayscale or screen time.

## Get started

You need:

- a phone with Android 15 or later that doesn't have Digital Wellbeing. The two can't be installed together, because the shim uses the same package name.
- a Pixel Watch, set up in the Pixel Watch app

1. Download the APK from [Releases](../../releases) and open it on your phone. Android may ask you to allow installs from your browser.
2. Open **Wellbeing shim** and tap **Grant Do Not Disturb access**. Pick **Wellbeing shim** from the list, turn on **Allow Modes access** and confirm.
3. Turn Do Not Disturb on or off on the watch. The phone should follow within a few seconds.

If it doesn't, check that **Do Not Disturb & Bedtime** is turned on in the Pixel Watch app's settings.

To set a schedule, turn on **Bedtime schedule** and pick the times and days. No battery exemption is needed. Just leave **Allow background usage** on for Wellbeing shim, or the schedule won't run until you open the app.

## Optional: follow an Android mode

<p align="center">
  <img src="docs/images/android-mode.png" alt="The shim set to follow the Sleeping mode, that mode's page in Android's settings, and its time schedule">
</p>

If your phone is rooted, Bedtime can follow a mode with a time schedule from **Settings → Modes**, such as Sleeping. You then set the times in Android's own settings, and the watch shows Bedtime whenever that mode is on.

1. Give Wellbeing shim superuser access in your root manager, then reopen it.
2. Under **Bedtime follows**, pick the mode.

If root goes away, the schedule in the app takes over until it's back.

## Privacy

The app has no internet access. It only answers the Pixel Watch app and `adb`. With root, it runs one short command that can list Android's scheduled modes and turn one of them on or off, and it keeps no root shell open.

## How it works

The Pixel Watch app checks that `com.google.android.apps.wellbeing` is installed, enabled and recent enough. It doesn't check who signed it. The shim uses that package name with a very high version code, and answers the calls the watch app makes to read and switch Bedtime and to read its schedule.

Apps can't see modes that belong to Android, which is why following one needs root. The root command is started through [libsu](https://github.com/topjohnwu/libsu).

## Build it yourself

You need JDK 21 and the Android SDK, with `ANDROID_HOME` set. On Windows, use `gradlew.bat`; on macOS and Linux, run `chmod +x gradlew` first.

```sh
./gradlew :app:assembleDebug        # app/build/outputs/apk/debug/app-debug.apk
./gradlew :app:testDebugUnitTest    # unit tests
```

A debug build is signed with a different key, so uninstall the release version before you install it.

To publish a new version, see [RELEASING.md](RELEASING.md).
