# Install Unlatch

You need two apps: one on the computer and one on the phone. Set up the computer first.

**Jump to:** [What you need](#what-you-need) · [Mac](#mac) · [Linux](#linux) · [Android phone](#android-phone) · [Add your computer](#add-your-computer) · [Update](#update) · [Remove](#remove) · [If something fails](#if-something-fails) · [How to use](usage.md)

```mermaid
flowchart TD
    A{Which computer?} -->|Mac| B[Install Unlatch-mac.zip]
    A -->|Linux| C[Run install.sh]
    B --> D[Install Unlatch.apk on the phone]
    C --> D
    D --> E[Pair over Bluetooth]
    E --> F[Scan or type the link code]
    F -->|Mac| G[Save the Mac password<br>with your fingerprint]
    F -->|Linux| H[Lock the computer and<br>unlock it from the phone]
    G --> H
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
5. A window shows your link code. Unlatch is in the menu bar: **Show Link Code…** brings the window back.
6. In that menu, turn on **Open at Login**.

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

3. A small window opens with the link code. Keep it open. Later, find it under **Unlatch** in your apps.

Unlatch starts by itself when you log in.

## Android phone

1. On the phone, download [`Unlatch.apk`](https://github.com/defUserName-404/unlatch/releases/latest/download/Unlatch.apk).
2. Open it, and allow your browser to install apps.
3. Open **Unlatch** and tap **Add a computer**.

## Add your computer

The phone app takes you through these steps.

### 1. Say which computer it is

<img src="img/phone-kind.png" width="240" alt="Add a computer: Mac or Linux">

### 2. Check that its app is installed

If you followed [Mac](#mac) or [Linux](#linux), tap **It's installed**.

<img src="img/phone-install-mac.png" width="240" alt="Steps to install on a Mac"> <img src="img/phone-install-linux.png" width="240" alt="Steps to install on Linux">

### 3. Pair them

1. Allow **Nearby devices**. This is Android's name for Bluetooth.
2. Tap **Make this phone visible**.
3. On the computer, open the Bluetooth settings and connect to the phone.
4. In Unlatch on the phone, tap your computer.

<img src="img/phone-connect-mac.png" width="240" alt="Connect them: the paired computer is listed">

### 4. Link with the code

Scan the QR code on the computer, or type its 16 letters and numbers.

- **Mac:** choose **Show Link Code…** in the menu bar.
- **Linux:** it is in the Unlatch window. Each code works once, for 10 minutes, while the window is open and the screen is not locked.

The window on the Mac:

<img src="img/mac-link-code.png" width="340" alt="The Mac's Link your phone window, with a QR code and the code below it">

On the phone, scanning it, or typing it:

<img src="img/phone-scan-mac.png" width="240" alt="Scan the code: the camera sees the QR code"> <img src="img/phone-code-mac.png" width="240" alt="Type the code, or scan it instead">

The code in these pictures is made up. **Keep yours to yourself**, and do not post a picture of it.

### 5. Save the Mac password

Only for a Mac. Type the password you log in with, then touch the sensor. It is saved encrypted on the phone, and only your fingerprint opens it. Linux needs no password.

<img src="img/phone-password.png" width="240" alt="Your Mac password, saved with a fingerprint">

### 6. Done

The last screen offers to add the Quick Settings tile.

<img src="img/phone-ready-mac.png" width="240" alt="The Mac is ready">

Next: [how to use Unlatch](usage.md).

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
| The computer is not in the phone's list | Pair it in the computer's Bluetooth settings, then wait a moment |
| The code is refused | [Messages when linking](troubleshooting.md#messages-when-linking) |

For everything else, see [troubleshooting](troubleshooting.md).
