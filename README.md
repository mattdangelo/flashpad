# Flashpad

A simple, minimal flashlight app written in Kotlin

[![MIT License](https://img.shields.io/badge/License-MIT-green.svg)](https://choosealicense.com/licenses/mit/)
[![GitHub issues open](https://img.shields.io/github/issues/mattdangelo/flashpad.svg?maxAge=2592000)]()
![GitHub commit activity](https://img.shields.io/github/commit-activity/w/mattdangelo/flashpad)

![Dragging up and down on the pad to change the brightness, turning SOS on and off, then recording a preset, playing it back and deleting it](./repo/demo.gif)

## About

Flashpad turns your phone's camera flash into a flashlight you control with one finger. The whole screen is a pad. Press anywhere on it to turn the flashlight on, and the higher you press, the brighter it shines. Slide your finger up or down to change the brightness, and let go to turn it off. Along the top of the pad are an SOS button and your presets, which are flash patterns you record on the pad and play back on a loop.

## Features

- Adjustable brightness: drag up and down on the pad to change the torch brightness. The pad colour also gets lighter as the torch gets brighter.
- Brightness indicator: the sun in the middle of the pad lights up one ray at a time as you drag higher, and its centre lights up at full brightness.
- SOS mode: tap the small "SOS" button in the top-left corner of the pad to flash the Morse code SOS pattern at the device's default torch brightness. The pad lights up with each flash. You can still use the pad while SOS is running. The flashlight shines at whichever is brighter, the SOS flash or your press, so pressing the pad can only add light. Tap "SOS" again to stop.
- Presets: record your own flash patterns and play them back on a loop. Tap the record button in the top-right corner, play a pattern on the pad, and tap it again to stop. Recording starts at your first press, and the time between your last release and the stop tap becomes the pause before the pattern repeats. Each recording, brightness changes included, is saved as a numbered button next to "SOS". Tap a preset to play it and tap it again to stop. Only one preset (SOS included) plays at a time. Long-press a preset and then tap the cross to delete it. You can keep up to 4 presets, and a recording stops on its own after a minute.

## Requirements

- Android 13 (API level 33) or newer. Flashpad uses the torch strength control that was added in this version.
- A device with a rear camera flash. On devices without adjustable torch strength, the pad simply turns the torch on and off.

## Installation

1. On your phone, open the [latest release](https://github.com/mattdangelo/flashpad/releases/latest) and download `flashpad-<version>.apk`.
2. Open the downloaded file. Android will ask you to allow installs from your browser (or file manager) the first time; allow it, then tap **Install**.

Every release is signed with the same key, so newer versions install over older ones. To check a download, compare its SHA-256 with the `.sha256` file attached to the release.

## Building from source

The app is written in Kotlin and uses Jetpack Compose for the user interface. It is built with Gradle using the included Gradle wrapper, so you do not need to install Gradle yourself. It targets API 36.

1. Clone the repository:

   ```
   git clone https://github.com/mattdangelo/flashpad.git
   ```

2. Open the project in Android Studio, or build from the command line:

   ```
   ./gradlew assembleDebug
   ```

   On Windows, use `gradlew.bat assembleDebug`.

3. Run the unit tests:

   ```
   ./gradlew testDebugUnitTest
   ```

Local release builds (`./gradlew assembleRelease`) are unsigned unless you provide the signing key the same way the release workflow does (see below).

## Releasing

Releases are built and published by GitHub Actions (`.github/workflows/release.yml`) when a version tag is pushed.

1. Bump `appVersion` in `app/build.gradle.kts` (e.g. `"1.2.0"`) in a pull request and merge it. `versionCode` is derived from it, so it always increases.
2. Tag the merge commit and push the tag:

   ```sh
   git checkout master && git pull
   git tag -a v1.2.0 -m "Flashpad 1.2.0"
   git push origin v1.2.0
   ```

The workflow checks the tag matches `appVersion`, runs the tests, builds a release APK signed with the release key, verifies the signature, and publishes a GitHub Release with `flashpad-<version>.apk`, its `.sha256` checksum and auto-generated release notes. `v*` tags can't be moved or deleted once pushed, so if a release goes wrong, fix it and release the next patch version.

### One-time setup: release signing key

Android only installs signed APKs, and updates must be signed with the same key as the installed version. Create the key once:

```sh
keytool -genkeypair -v -keystore flashpad-release.jks -alias flashpad \
  -keyalg RSA -keysize 4096 -validity 10000
```

(`keytool` ships with the JDK; if it isn't on your `PATH`, run it from the JDK's `bin` folder, e.g. `& "C:\Program Files\Java\jdk-21\bin\keytool.exe" ...` in PowerShell.) Create it outside the repository.

Then add it to the repository as Actions secrets (Settings → Secrets and variables → Actions), or with the GitHub CLI. The two password commands prompt for the value:

```sh
base64 -w0 flashpad-release.jks | gh secret set FLASHPAD_KEYSTORE_BASE64
gh secret set FLASHPAD_KEYSTORE_PASSWORD
gh secret set FLASHPAD_KEY_ALIAS --body flashpad
gh secret set FLASHPAD_KEY_PASSWORD
```

In PowerShell, replace the first line with:

```powershell
[Convert]::ToBase64String([IO.File]::ReadAllBytes("flashpad-release.jks")) | gh secret set FLASHPAD_KEYSTORE_BASE64
```

Then do a dry run, which builds and signs with the real key but publishes nothing, and check it succeeds before tagging a release:

```sh
gh workflow run release.yml
gh run watch $(gh run list --workflow release.yml --limit 1 --json databaseId -q '.[0].databaseId')
```

**Back up `flashpad-release.jks` and its passwords somewhere safe** (e.g. a password manager) and never commit them (`*.jks` is git-ignored). If the key is lost, future releases can't be installed as updates over existing installs.

## License

This project is licensed under the [MIT License](https://choosealicense.com/licenses/mit/).
