# Development

## You need

- macOS with Xcode's command line tools
- JDK 17. Newer versions may not work: Gradle fails on JDK 25 here. If it is not your default, set `JAVA_HOME`
- The Android SDK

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
```

| Tested automatically | Needs real devices |
|---|---|
| Rules for typing, messages, signatures, link codes, versions, key codes, QR reading | Bluetooth, typing at the login window, fingerprint, installing updates |

After changing Bluetooth, the vault or the updater, try on real devices: an unlock, an unlock with the screen off, turning Bluetooth off and on on each side, and replacing the password.

## Trying a build on a phone

Turn off **Use Unlatch** in the app first, and wait until its notification is gone. Installing while it is connected can leave the phone's Bluetooth stuck.

## Logs

- **Phone:** open **Settings > Activity** in the app.
- **Mac:**

```sh
log stream --predicate 'subsystem == "com.defusername.unlatch.mac"'
```

## Where to change what

| To change | Look at |
|---|---|
| A message between the apps | Both `protocol/MacMessage.kt` and `UnlatchCore/Wire.swift`, their tests, and [protocol.md](protocol.md) |
| When the phone may type | `security/UnlockPolicy.kt`, and add a test |
| What the user is told | `core/Status.kt`, `core/Problem.kt`, `unlock/UnlockService.kt`, `Menu/StatusMenu.swift` |
| How the app looks | `ui/` |

[architecture.md](architecture.md) explains the folders.
