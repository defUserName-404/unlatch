<img src="docs/icon.png" width="96" alt="">

# Unlatch

Unlock your Mac with the fingerprint sensor on your Android phone.

Press a key on the locked Mac, then unlock your phone with your fingerprint as usual. The phone types your Mac password for you. If the phone is already unlocked, you get a notification to tap instead.

![Setup, linking and home screens](docs/screens.png)

> **Status: early.** Typing on the Mac lock screen and the phone to Mac link have been tested on a Mac mini M4 (macOS 27) and a Redmi Note 11 Pro (Android 13). A complete unlock with a real password has not been tested yet.

## How it works

macOS has no way for an app to unlock the screen, so the phone acts as a Bluetooth keyboard and types the password.

| Part | What it does |
|---|---|
| `android/` | The phone app. Keeps the password, acts as the keyboard, decides when to type. |
| `mac/` | A menu bar app. Tells the phone when the Mac is locked and a key was pressed. Never sees the password. |

The phone types only when all of these are true:

- The Mac is locked, and a key was pressed on it in the last 15 seconds (60 after you tap the notification).
- The phone was unlocked with a fingerprint in the last 15 seconds. A PIN does not count.
- The Mac has just answered a signed challenge saying that it is locked.
- No earlier attempt failed since you last logged in. It tries once, then waits for you.

## Security

- The password is encrypted with a key in the phone's secure hardware. Only a fingerprint opens it, and enrolling a new fingerprint destroys the key.
- The link code (80 bits) is shown on the Mac as a QR code and as text. It never travels over Bluetooth. It signs the Mac's answers, so another device cannot pretend to be your Mac.
- The phone app has no internet permission. The camera is used only to scan the QR code, on the phone itself.
- The password does travel over the Bluetooth keyboard connection, protected by Bluetooth's own encryption, as with any wireless keyboard.
- Anyone who can unlock your phone with a fingerprint can unlock your Mac.

After a restart, FileVault needs the password typed by hand.

## Install

You need Xcode's command line tools, JDK 17 and the Android SDK.

Mac:

```sh
mac/build.sh
cp -R mac/build/Unlatch.app ~/Applications/
open ~/Applications/Unlatch.app
```

Set `SIGN_ID` to a code signing identity to keep macOS permissions across rebuilds.

Phone, with USB debugging on:

```sh
cd android
./gradlew :app:assembleRelease
adb install app/build/outputs/apk/release/app-release.apk
```

Use the release build for real passwords. Debug builds can be inspected and allow screenshots.

Then open Unlatch on the phone and follow its four steps.

Before updating or removing the phone app, turn off **Unlock my Mac** in it. Otherwise Android's Bluetooth can get stuck until you turn it off and on.

## Tests

```sh
(cd android && ./gradlew :app:testReleaseUnitTest)
(cd mac && swift test)
```

## Limits

- Passwords must use characters found on a US keyboard.
- One phone and one Mac.
- Linux (GNOME) is planned.
