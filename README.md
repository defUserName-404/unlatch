<img src="docs/icon.png" width="96" alt="">

# Unlatch

Unlock your Mac or Linux computer with the fingerprint sensor on your Android phone.

With your phone unlocked, in any app, swipe down and tap Unlatch, then touch the sensor. Your computer unlocks. If it is not connected, the app opens and says why.

![Home with a locked Mac and a Linux computer, adding a computer, the page of a computer, and settings](docs/screens.png)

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

With several computers, tap **Add** on the home screen for each. A tap on a computer there shows it in the big card, and a tap on the card unlocks it. If more than one is locked, Unlatch starts with the Mac it is connected to, and **Another computer** shows the rest. One touch never unlocks more than one.

Tap Unlatch in its notification, in the app, or in Quick Settings. The app offers to add the tile at the end of setup, and in **Settings**; before Android 13, edit your tiles and add **Unlock computer**.

## Security

- The Mac password is encrypted on the phone, and only a fingerprint opens it. Enrolling a new fingerprint destroys the key.
- The computer's answers are signed with a key from the link code, which never travels over Bluetooth, so another device cannot pretend to be your computer.
- On Linux, the phone's message is signed too, with a key that never leaves the phone and that only a fingerprint opens. The code links one phone, once, and cannot unlock anything.
- The apps use the internet only to download updates from this repository, and accept only updates signed with the same key.
- Anyone who can unlock your phone with a fingerprint can unlock your computer.

After a restart, FileVault needs the password typed by hand. [More about security](docs/security.md), including what it does not protect against.

## Install

Download the file for your computer and the one for your phone from the [latest release](https://github.com/defUserName-404/unlatch/releases/latest).

- **Mac** (macOS 14 or later, Apple silicon): unzip `Unlatch-mac.zip`, move Unlatch to your Applications folder and open it. Apple has not checked this app, so macOS blocks it the first time: go to System Settings > Privacy & Security and choose **Open Anyway**. Then turn on **Open at Login** in its menu.
- **Linux** (GNOME, and probably KDE Plasma, with systemd): unpack `Unlatch-linux.tar.gz`, open a terminal in its folder and run `./install.sh`. It needs no root, and opens a small window with the link code. Later, find it in your apps, for example to link another phone or remove this one. It needs GTK 4, which GNOME already has. `./install.sh --remove` removes it.
- **Phone** (Android 11 or later): open `Unlatch.apk` and allow your browser to install apps. Then open Unlatch, tap **Add a computer** and follow its steps. It checks the link code with your computer, and ends with a first try.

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

## Documentation

| | |
|---|---|
| [Architecture](docs/architecture.md) | The parts, how an unlock works, and why it is built this way |
| [Protocol](docs/protocol.md) | What the two apps say to each other |
| [Security](docs/security.md) | Where the secrets are, and the limits |
| [Development](docs/development.md) | Build, test and debug |
| [Releasing](docs/releasing.md) | Make a release, signing keys, how updates work |
| [Troubleshooting](docs/troubleshooting.md) | Status messages and fixes |
