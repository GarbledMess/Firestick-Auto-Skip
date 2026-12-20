# Firestick Auto Skip

An Android app for Fire TV that presses **Skip Intro**, **Skip Recap**, **Skip Credits**, **Next Episode**, **Still watching?** and **Skip Ad** buttons for you, in any streaming app.

It uses an Android accessibility service to read button labels on screen and press the matching button. Nothing leaves the device, and there is no tracking.

> **Status: spike / early test build.** The goal right now is to find out which apps show their skip buttons to accessibility services, and whether the app can switch itself on without a computer. Expect rough edges.

## Which Fire TVs work

| Works (Fire OS, Android-based) | Does not work (Vega OS, no APK installs) |
| --- | --- |
| Fire TV Stick 4K Plus, 4K Max, Fire TV Cube, 1st-gen Stick HD (2024), older Sticks, TVs with Fire TV built in | Fire TV Stick 4K Select, 2nd-gen Stick HD (2026), 3rd-gen Stick 4K |

Check under **Settings > My Fire TV > About**. A software version that starts with 1 or 2 means Vega OS.

## Install

1. **Settings > My Fire TV > About**: press OK on the device name 7 times to unlock Developer options.
2. **Settings > My Fire TV > Developer options**: turn on **Install unknown apps** for Downloader, and turn on **ADB debugging**. ADB debugging is only needed for the no-computer setup in the next section.
3. In Downloader, open the latest APK from this repo's **Releases** page and install it.

## Switch it on

Open **Auto Skip**. Its setup buttons try these routes, easiest first:

1. **Turn on automatically (no computer).** The app connects to the Fire TV's own ADB and grants itself permission to switch on its service. The first time, the TV asks *"Allow USB debugging?"*: tick **Always allow** and press **Allow**. Needs Fire OS 7 or newer.
2. **Open Accessibility settings.** This works where Fire OS lists third-party services. On many Fire OS 8 builds the page is blank.
3. **Command from a phone or computer** on the same Wi-Fi:
   `adb shell pm grant io.github.garbledmess.autoskip android.permission.WRITE_SECURE_SETTINGS`
   Then open the app again.

Once it's on, you can turn ADB debugging off again.

## Settings

- A switch for each skip type. Intro, recap, credits and skippable ads are **on** by default. Next episode and still watching are **off**, because they keep a binge going.
- An optional delay before pressing, so you see the button first.
- **Mute during ads that can't be skipped** is off by default. It only mutes; it never blocks or jumps past ads.

## Help add apps (capture mode)

1. Turn on **Capture mode**, then play a few episodes in the apps you want supported. Let a skip button or ad appear in each.
2. Tap **Start capture download page** and open the address it shows on your phone (on the same Wi-Fi).
3. Download the `.json` files and attach them to an issue. Each one is a list of button names and IDs on screen. It contains no pictures or video, but it does include any text that was on screen, such as a profile name.

Each capture becomes a test fixture in `core/src/test/resources/fixtures/`, and the rule goes in [`rules/rules.json`](rules/rules.json).

## Project layout

| Path | What |
| --- | --- |
| `core/` | Pure Kotlin rule engine and capture format, with unit tests (`./gradlew :core:test -PskipAndroid=true` runs without the Android SDK) |
| `app/` | The Fire TV app: accessibility service, setup, settings, capture |
| `rules/rules.json` | Button labels and IDs, per skip type, language and app |

## Releasing

1. Bump `appVersionName` and `appVersionCode` in `gradle.properties` in the PR.
2. After merge, tag `main` with `v<appVersionName>` (for example `v0.1.0`). The Release workflow builds the APK and attaches it to a GitHub release.
3. To let updates install over each other, add a signing key as repo secrets: `KEYSTORE_BASE64`, `SIGNING_STORE_PASSWORD`, `SIGNING_KEY_ALIAS`, `SIGNING_KEY_PASSWORD`. Without these, each release is signed with a throwaway key and you must uninstall before updating.

## Not in scope

Blocking ads, jumping past ads that can't be skipped, or changing other apps in any way. Auto Skip only presses buttons you could press yourself with the remote.
