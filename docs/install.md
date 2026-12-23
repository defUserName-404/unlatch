# Install Unlatch

You need two apps: one on the computer and one on the phone. Install on the computer first. This page is only about downloading and installing: [How to use](usage.md) covers setting up and unlocking.

**Jump to:** [What you need](#what-you-need) · [Mac](#mac) · [Linux](#linux) · [Android phone](#android-phone) · [Update](#update) · [Remove](#remove) · [If something fails](#if-something-fails) · [Set up and use](usage.md)

```mermaid
flowchart TD
    A{Which computer?} -->|Mac| B[Install Unlatch-mac.zip]
    A -->|Linux| C[Run install.sh]
    B --> D[Install Unlatch.apk on the phone]
    C --> D
    D --> E[Set up]
```

## What you need

| | |
|---|---|
| **Phone** | Android 11 or later, with a fingerprint sensor and at least one fingerprint saved |
| **Mac** | macOS 14 or later, Apple silicon |
| **Linux** | GNOME, and probably KDE Plasma. systemd, BlueZ, GTK 4 and Python 3.9 or later |
| **Both** | Bluetooth |

All the files are on the [latest release](https://github.com/defUserName-404/unlatch/releases/latest).

## Mac

1. Download [`Unlatch-mac.zip`](https://github.com/defUserName-404/unlatch/releases/latest/download/Unlatch-mac.zip) and unzip it.
2. Move **Unlatch** to your Applications folder and open it.
3. macOS blocks it the first time, because Apple has not checked this app. Go to **System Settings > Privacy & Security** and choose **Open Anyway**.
4. Allow Bluetooth when macOS asks.
5. Unlatch is now in the menu bar. In its menu, turn on **Open at Login**.

The phone app shows these steps too:

<img src="img/phone-install-mac.png" width="240" alt="Steps to install on a Mac">

Next: [Android phone](#android-phone).

## Linux

1. Install what is missing. GNOME desktops usually have all of it.

   Debian and Ubuntu:

   ```sh
   sudo apt install python3-gi gir1.2-gtk-4.0 bluez
   ```

   Fedora:

   ```sh
   sudo dnf install python3-gobject gtk4 bluez
   ```

   Arch:

   ```sh
   sudo pacman -S python-gobject gtk4 bluez
   ```

2. Download, unpack and install. Do not use `sudo`: it installs for your user only.

   ```sh
   curl -LO https://github.com/defUserName-404/unlatch/releases/latest/download/Unlatch-linux.tar.gz
   tar -xzf Unlatch-linux.tar.gz
   ./unlatch-linux/install.sh
   ```

3. A small window opens. Later, find it under **Unlatch** in your apps.

Unlatch starts by itself when you log in.

The phone app shows these steps too:

<img src="img/phone-install-linux.png" width="240" alt="Steps to install on Linux">

## Android phone

1. On the phone, download [`Unlatch.apk`](https://github.com/defUserName-404/unlatch/releases/latest/download/Unlatch.apk).
2. Open it, and allow your browser to install apps.

Next: [set up](usage.md#set-up).

## Update

All three update themselves. On the phone, tap **Install** when the home screen offers an update. Linux 2.0.0 and earlier cannot update itself: run the [Linux](#linux) commands once. [How updates work](releasing.md#how-the-apps-update)

## Remove

- **Phone:** turn off **Use Unlatch** in its **Settings** first, then remove the app. Otherwise Android's Bluetooth can get stuck until you turn it off and on.
- **Mac:** turn off **Open at Login** in the menu, choose **Quit Unlatch**, and move the app to the Trash.
- **Linux:** run `./unlatch-linux/install.sh --remove`. If you no longer have the folder, download and unpack it again.

## If something fails

| What happens | What to do |
|---|---|
| macOS does not open the app | **System Settings > Privacy & Security > Open Anyway** |
| `unlatch: run this as yourself, not as root` | Run `install.sh` without `sudo` |
| `unlatch: GTK 4 for Python is missing` or `unlatch: BlueZ is missing` | Install the [Linux](#linux) packages |

For everything else, see [troubleshooting](troubleshooting.md).
