<img src="docs/icon.png" width="96" alt="">

# Unlatch

Unlock your Mac or Linux computer with the fingerprint sensor on your Android phone.

**Install:** [Mac](docs/install.md#mac) · [Linux](docs/install.md#linux) · [Android phone](docs/install.md#android-phone) · **Use:** [Set up](docs/usage.md#set-up) · [How to use](docs/usage.md) · **Help:** [Troubleshooting](docs/troubleshooting.md) · **Code:** [For developers](#for-developers)

With your phone unlocked, in any app, swipe down and tap Unlatch, then touch the sensor. Your computer unlocks. If it is not connected, the app opens and says why.

![The Mac's link code window with its QR code, the phone scanning it, the Unlock computer tile in Quick Settings, a drawing of the fingerprint prompt, and the Mac unlocked](docs/screens.png)

> **Status: early.** It works on a Mac mini M4 (macOS 27) with a Redmi Note 11 Pro (Android 13), about 2.5 seconds from fingerprint to unlocked. Not tested yet: waking from sleep, a dark screen, long use. **Linux support is new, and has been tried on one computer.**

## How it works

macOS has no way for an app to unlock the screen, so the phone acts as a Bluetooth keyboard and types the password. Linux does have a way, so there the phone sends a signed message, and needs no password.

| Part | What it does |
|---|---|
| `android/` | The phone app. Keeps the password, acts as the keyboard, decides when to type. |
| `mac/` | A menu bar app. Tells the phone when the Mac is locked, and turns the screen on before typing. Never sees the password. |
| `linux/` | A background service. Tells the phone when the computer is locked, and unlocks it when the phone sends the right signature. |

The phone unlocks only when all of these are true:

- The phone is unlocked.
- You tapped Unlatch and touched the sensor for this one unlock. Unlocking the phone does not count.
- The computer then answers a signed challenge saying that it is locked.

[How to use it](docs/usage.md) on the phone, the Mac and Linux, also with several computers.

## Security

- The Mac password is encrypted on the phone, and only a fingerprint opens it. Enrolling a new fingerprint destroys the key.
- The computer's answers are signed with a key from the link code, which never travels over Bluetooth, so another device cannot pretend to be your computer.
- On Linux, the phone's message is signed too, with a key that never leaves the phone and that only a fingerprint opens. The code links one phone, once, and cannot unlock anything.
- The apps use the internet only to download updates from this repository, and accept only updates signed with the same key.
- Anyone who can unlock your phone with a fingerprint can unlock your computer.

After a restart, FileVault needs the password typed by hand. [More about security](docs/security.md), including what it does not protect against.

## Install

The [install guide](docs/install.md) covers downloading and installing, computer first. Then [set them up](docs/usage.md#set-up).

| On | You need | Steps |
|---|---|---|
| Mac | macOS 14 or later, Apple silicon | [Install on a Mac](docs/install.md#mac) |
| Linux | GNOME, and probably KDE Plasma, with systemd | [Install on Linux](docs/install.md#linux) |
| Phone | Android 11 or later | [Install on the phone](docs/install.md#android-phone) |

## Updates

All three look for new releases by themselves: the Mac and Linux every 6 hours, the phone at most every 12 hours. If the phone app and the computer's differ, the older one looks right away.

The Mac and Linux install an update by themselves, never while locked. Their menu and window show the version, and have **Check for updates**. Linux 2.0.0 cannot do this yet: download the next release and run `./install.sh` once.

On the phone, an update that is ready appears on the home screen. Tap **Install**, and allow it the first time. After that, updates install by themselves where Android lets them.

If a new version no longer works with the other app, unlocking stops until both have it, and the apps say which one to update. [How updates work](docs/releasing.md#how-the-apps-update)

Before removing the phone app, turn off **Use Unlatch** in its **Settings**. Otherwise Android's Bluetooth can get stuck until you turn it off and on.

## Limits

- Mac passwords must use characters found on a US keyboard.
- A computer works with one phone. A phone works with several computers, which has been tried with one Mac and one Linux computer, **but not yet with several Macs**.
- With several Macs, unlocking another one than last time takes longer: the phone can be a keyboard for only one at a time.
- On Linux, it opens the lock screen, not the login screen after a restart. Lock screens that ignore `loginctl unlock-session`, such as plain swaylock, do not work.

Something not working? The top of the phone app says what is wrong. See also [troubleshooting](docs/troubleshooting.md).

## For developers

```sh
git clone https://github.com/defUserName-404/unlatch.git
```

Three apps in one repository: `android/` (Kotlin and Compose), `mac/` (Swift) and `linux/` (Python). [Start here](docs/development.md#start-here) to build and test them.

## Documentation

| | |
|---|---|
| [Install](docs/install.md) | Download and install |
| [How to use](docs/usage.md) | Set up, unlock, and what each app offers |
| [Architecture](docs/architecture.md) | The parts, how an unlock works, and why it is built this way |
| [Protocol](docs/protocol.md) | What the two apps say to each other |
| [Security](docs/security.md) | Where the secrets are, and the limits |
| [Development](docs/development.md) | Build, test and debug |
| [Releasing](docs/releasing.md) | Make a release, signing keys, how updates work |
| [Troubleshooting](docs/troubleshooting.md) | Status messages and fixes |

## License

[MIT](LICENSE)
