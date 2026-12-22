# Development

## You need

- macOS with Xcode's command line tools
- JDK 17. Newer versions may not work: Gradle fails on JDK 25 here. If it is not your default, set `JAVA_HOME`
- The Android SDK

The Linux helper needs no build. Its tests run anywhere with Python 3.9 or later and the `openssl` command.

## Build

```sh
mac/build.sh                                        # mac/build/Unlatch.app
(cd android && ./gradlew :app:assembleRelease)      # android/app/build/outputs/apk/release/app-release.apk
```

These are development builds, version `0.0.0`. They never update themselves and cannot be installed over a release, because they are signed with a different key.

Debug builds of the phone app can be inspected and allow screenshots. **Never use one with a real password.**

## Test

```sh
(cd android && ./gradlew :app:testReleaseUnitTest :app:lintRelease)
(cd mac && swift test)
python3 -m unittest discover -s linux/tests
```

| Tested automatically | Needs real devices |
|---|---|
| Rules for typing and for unlocking Linux, messages, signatures, link codes, versions, key codes, QR reading | Bluetooth, typing at the login window, unlocking a Linux desktop, fingerprint, installing updates |

After changing Bluetooth, the vault or the updater, try on real devices: an unlock, an unlock with the screen off, turning Bluetooth off and on on each side, and replacing the password.

## Trying a build on a phone

Turn off **Use Unlatch** in the app's **Settings** first, and wait until its notification is gone. Installing while it is connected can leave the phone's Bluetooth stuck.

## Logs

- **Phone:** open **Settings > Activity** in the app.
- **Mac:**

```sh
log stream --predicate 'subsystem == "com.defusername.unlatch.mac"'
```

- **Linux:**

```sh
journalctl --user -u unlatch -f
```

## Trying it on Linux

Run `linux/install.sh` from a clone. Then check: linking, an unlock, an unlock with the screen off, after sleep, and after `sudo systemctl restart bluetooth`. If the phone says that the computer did not unlock, see whether `loginctl unlock-session` alone opens the lock screen.

## Where to change what

| To change | Look at |
|---|---|
| A message between the apps | `protocol/MacMessage.kt`, `UnlatchCore/Wire.swift` and `linux/unlatch_core.py`, their tests, and [protocol.md](protocol.md) |
| When the phone may type | `security/UnlockPolicy.kt`, and add a test |
| When Linux unlocks | `UnlockFlow` in `linux/unlatch_core.py`, and add a test |
| What the user is told | `core/Status.kt`, `core/Problem.kt`, `unlock/UnlockService.kt`, `Menu/StatusMenu.swift` |
| How the app looks | `ui/` |

[architecture.md](architecture.md) explains the folders.
