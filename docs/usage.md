# How to use Unlatch

For after [installing](install.md).

**Jump to:** [Unlock](#unlock) · [Android phone](#android-phone) · [Mac](#mac) · [Linux](#linux) · [Several computers](#several-computers) · [Install guide](install.md) · [Troubleshooting](troubleshooting.md)

## Unlock

1. Lock the computer: **Control + Command + Q** on a Mac, **Super + L** on Linux.
2. With your phone unlocked, in any app, swipe down and tap **Unlock computer**.
3. Touch the fingerprint sensor.

The computer unlocks. If it is not connected, the app opens and says why.

<img src="img/phone-tile.png" width="240" alt="The Unlock computer tile in Quick Settings, showing that a computer is locked"> <img src="img/phone-locked.png" width="240" alt="The app with a locked Mac: Tap to unlock"> <img src="img/phone-prompt.png" width="240" alt="Drawing of the fingerprint prompt: Unlock Desk Mac"> <img src="img/phone-unlocked.png" width="240" alt="The app after unlocking: Unlocked">

The fingerprint prompt is a drawing, because it could not be captured. It looks a little different on each phone.

Unlocking your phone does not unlock the computer. Every unlock needs its own tap and fingerprint.

## Android phone

There are three places to tap:

| Where | How |
|---|---|
| Quick Settings | The **Unlock computer** tile. The app offers to add it at the end of setup, and in **Settings**. Before Android 13, edit your tiles and add it |
| Notification | Tap Unlatch's notification |
| The app | Tap the big card |

On the home screen, tap the name of a computer at the top of the card to **Link again**, **Change saved password** or **Remove** it.

In **Settings**:

- **Use Unlatch** turns it off and on.
- **Check for updates** looks for a new version now.
- **Activity** lists what happened recently. Start there when something fails.

## Mac

Unlatch is in the menu bar. Its icon is dimmed while the phone is not connected.

| In the menu | What it does |
|---|---|
| First line | Says whether the phone is connected, or which app needs an update |
| **Show Link Code…** | Shows the code to link your phone |
| **Open at Login** | Starts Unlatch with the Mac |
| **Check for Updates…** | Looks for a new version now |
| **Quit Unlatch** | Stops it. The phone cannot unlock the Mac until you open it again |

You do not need to open anything to unlock. The phone types your password, and the screen turns on by itself first.

## Linux

A service runs in the background. Open **Unlatch** from your apps only to see its state or change something.

| In the window | What it does |
|---|---|
| The title | **Phone connected**, **Waiting for your phone**, or what is wrong |
| **Link a phone again…** | Shows a new code. It works once |
| **Remove this phone…** | The phone cannot unlock this computer until you link it again |
| **Check for updates** | Looks for a new version now |

Unlocking opens the lock screen, not the login screen after a restart. To see what happened:

```sh
journalctl --user -u unlatch
```

## Several computers

- Tap **Add** on the home screen for each one.
- A tap on a computer there shows it in the big card. A tap on the card unlocks it.
- If more than one is locked, Unlatch starts with the Mac it is connected to. **Another computer** shows the rest.
- One touch never unlocks more than one.
- With several Macs, unlocking another one than last time takes longer: the phone can be a keyboard for only one at a time.
