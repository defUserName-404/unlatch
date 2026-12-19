<img src="docs/icon.png" width="96" alt="">

# Unlatch

Unlock your Mac with the fingerprint sensor on your Android phone.

With your phone unlocked, in any app, swipe down and tap Unlatch, then touch the sensor. Your Mac unlocks. If the Mac is not connected, the app opens and says why.

![Setup, linking and home screens](docs/screens.png)

> **Status: early.** It works on a Mac mini M4 (macOS 27) with a Redmi Note 11 Pro (Android 13), about 2.5 seconds from fingerprint to unlocked. Not tested yet: waking from sleep, a dark screen, long use.

## How it works

macOS has no way for an app to unlock the screen, so the phone acts as a Bluetooth keyboard and types the password.

| Part | What it does |
|---|---|
| `android/` | The phone app. Keeps the password, acts as the keyboard, decides when to type. |
| `mac/` | A menu bar app. Tells the phone when the Mac is locked, and turns the screen on before typing. Never sees the password. |

The phone types only when all of these are true:

- The phone is unlocked.
- You tapped Unlatch and touched the sensor for this one unlock. Unlocking the phone does not count.
- The Mac then answers a signed challenge saying that it is locked.

Tap Unlatch in its notification, in the app, or in Quick Settings: edit the tiles and add **Unlock Mac**.

## Security

- The password is encrypted with a key in the phone's secure hardware. Only a fingerprint opens it, and enrolling a new fingerprint destroys the key.
- The link code (80 bits) is shown on the Mac as a QR code and as text. It never travels over Bluetooth. It signs the Mac's answers, so another device cannot pretend to be your Mac.
- The phone app uses the internet only to download updates from this repository. It sends nothing. The camera is used only to scan the QR code, on the phone itself.
- Updates must be signed with the same key as the installed app: Android checks this on the phone, and Unlatch checks it on the Mac.
- On the Mac, the link code is in a file that only your account can read.
- The password does travel over the Bluetooth keyboard connection, protected by Bluetooth's own encryption, as with any wireless keyboard.
- Anyone who can unlock your phone with a fingerprint can unlock your Mac.

After a restart, FileVault needs the password typed by hand.

## Install

Download both files from the [latest release](https://github.com/defUserName-404/unlatch/releases/latest).

- **Mac** (macOS 14 or later, Apple silicon): unzip `Unlatch-mac.zip`, move Unlatch to your Applications folder and open it. Apple has not checked this app, so macOS blocks it the first time: go to System Settings > Privacy & Security and choose **Open Anyway**. Then turn on **Open at Login** in its menu.
- **Phone** (Android 11 or later): open `Unlatch.apk` and allow your browser to install apps. Then open Unlatch and follow its four steps.

## Updates

Both apps look for a new release by themselves.

- **Mac:** every 6 hours, while unlocked. It installs the update and reopens. You can also choose **Check for Updates…** in the menu.
- **Phone:** at most every 12 hours, right after your Mac unlocks. Tap **Updates** in the app once to allow it. If your phone wants a tap for each update, Unlatch shows a quiet notification instead.

Before removing the phone app, turn off **Unlock my Mac** in it. Otherwise Android's Bluetooth can get stuck until you turn it off and on.

## Make a release

```sh
git tag v1.2.3
git push origin v1.2.3
```

The push builds, tests and signs both apps on this Mac, then uploads them as a GitHub release. If a build or test fails, the tag is not pushed. A tag such as `v1.2.3-test` becomes a pre-release, which the apps ignore.

Once per clone: `git config core.hooksPath .githooks`

The signing keys are in `~/.unlatch-release`, and their password is in the login keychain under `unlatch-release`. **Back up both.** Without them, no new version can be installed over an old one.

## Build it yourself

You need Xcode's command line tools, JDK 17 and the Android SDK. These builds never update themselves, and cannot be installed over a release.

```sh
mac/build.sh                                        # mac/build/Unlatch.app
(cd android && ./gradlew :app:assembleRelease)      # app/build/outputs/apk/release/app-release.apk
```

Debug builds of the phone app can be inspected and allow screenshots, so do not use them with a real password.

## Tests

```sh
(cd android && ./gradlew :app:testReleaseUnitTest)
(cd mac && swift test)
```

## Limits

- If the phone keeps saying "Waiting for the Mac app", turn Bluetooth off and on on the Mac.
- Passwords must use characters found on a US keyboard.
- One phone and one Mac.
- Linux (GNOME) is planned.
