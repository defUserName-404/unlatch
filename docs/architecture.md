# Architecture

An app on the phone and one on the computer, talking over Bluetooth. No server, no account.

```
 Phone (android/)                                     Mac (mac/)
 ┌──────────────────────────────┐                     ┌──────────────────────────┐
 │ UnlockService                │   text lines        │ UnlockFlow               │
 │  ├ MacChannel ───────────────┼── RFCOMM ──────────▶│  └ PhoneLink             │
 │  ├ UnlockPolicy, HelperAuth  │                     │                          │
 │  ├ PasswordVault             │   key presses       │                          │
 │  └ HidKeyboard ──────────────┼── HID keyboard ────▶│ macOS login window       │
 └──────────────────────────────┘                     └──────────────────────────┘
```

The phone makes every decision. The Mac app reports whether the Mac is locked and turns the screen on. It never sees the password.

Linux needs no keyboard: `linux/` takes the place of the Mac app, and unlocks by itself when the phone sends a signed `UNLOCK`.

## One unlock

1. The user taps Unlatch (notification, Quick Settings tile or app). `PromptActivity` asks for a fingerprint.
2. The `ComputerSession` of that computer asks `UnlockPolicy` for a new random question and sends `CHECK <nonce>`.
3. The Mac turns its screen on if needed, then answers with a signed `REPLY`.
4. `HelperAuth` checks the signature. `UnlockPolicy` checks that the answer belongs to this question and came from the computer that was asked, says "locked", and came within 4 seconds.
5. `UnlockPolicy` checks that the keyboard is connected to that same Mac. `PasswordVault` opens the password, and `HidKeyboard` clears the field, types it and presses Enter.
6. The Mac app reports `STATE UNLOCKED`. If that does not come within 10 seconds, the phone shows why.

On Linux, the computer also sends a challenge in step 3. In step 5 the phone signs it with a key that the fingerprint opened, and the computer checks that and unlocks. `Computer.platform` says which kind it is.

The messages are described in [protocol.md](protocol.md).

## Phone app

`android/app/src/main/java/com/defusername/unlatch/`

| Package | Holds | May use |
|---|---|---|
| `core/` | Settings, event log, current status, the last failure, the link code check, what the updater is doing | nothing else here |
| `protocol/` | Messages, link code, version numbers. Plain Kotlin, the twin of `UnlatchCore` on the Mac | nothing else here |
| `bluetooth/` | The keyboard and the text channel | `core` |
| `security/` | Fingerprint prompt, password storage, signature check, the rules for typing | `core`, `protocol` |
| `update/` | Finding and installing releases | `core`, `protocol` |
| `unlock/` | `UnlockService` with one `ComputerSession` per computer, the fingerprint screen, start after a restart | all of the above |
| `ui/` | Compose screens. The little logic they have is in `home/CardText.kt` (what the card says and does) and `home/Setup.kt` (the next step), both unit tested: `components/`, `home/`, `settings/`, `setup/`, `activity/` | `core`, `protocol`, `bluetooth.Keyboard` |
| top level | `MainActivity` (setup and navigation) and `UnlockTile` (Quick Settings) | everything |

Notifications in `unlock` and `update` also open `MainActivity`. That is the only reference back up.

**Do not move or rename `MainActivity` or `UnlockTile`.** Android knows them by their full names. Renaming them can remove the home screen icon and the tile from phones that already have the app.

`Updater` does not know `UnlockService`. The service registers itself as `Updater.Host`, so that it can disconnect before Android replaces the app.

**Threads:** everything in `UnlockService`, `HidKeyboard` and `UnlockPolicy` runs on one handler thread called `unlock`. `MacChannel` reads on its own thread and passes each line to that handler. `Updater` works on a short-lived thread.

## Mac app

`mac/Sources/`

| Folder | Holds |
|---|---|
| `UnlatchCore/` | Messages, link code, version numbers. No AppKit or Bluetooth, so all of it is tested |
| `Unlatch/App/` | Start and stop, and the half-second timer that drives the rest |
| `Unlatch/Menu/` | Menu bar icon and menu, the link code window, and the progress of an update |
| `Unlatch/Link/` | `PhoneLink` (Bluetooth), `UnlockFlow` (what to say and answer), the link code file |
| `Unlatch/System/` | Lock state and screen power |
| `Unlatch/Update/` | Finding and installing releases |

Everything runs on the main thread, except unpacking and checking an update.

## Linux helper

`linux/`

| File | Holds |
|---|---|
| `unlatch_core.py` | Messages, signatures, the rules for unlocking, the QR code. No D-Bus or Bluetooth, so all of it is tested |
| `unlatch.py` | Bluetooth through BlueZ, the lock state through logind, and its state for the window |
| `unlatch_p256.py` | Checks the phone's signature. Python cannot do that by itself, and so nothing has to be installed |
| `unlatch_update.py` | Finding, checking and installing releases. No D-Bus or GTK, so all of it is tested |
| `unlatch_window.py` | The window: links or removes a phone, and shows the state. A process of its own, which the service does not need |
| `unlatch.service` | Starts it with the desktop, as the user |
| `com.defusername.unlatch.desktop` | The entry among the apps |
| `install.sh` | Installs into `~/.local`, or removes |

It uses the system's own Python, its GObject package and GTK 4, and nothing else.

## Decisions worth knowing

- **The phone calls the Mac.** macOS 27 does not refresh its list of the phone's services while connected, so the Mac cannot find the app.
- **The Mac app offers a new channel each time it starts.** macOS holds on to calls that came while the app was not running, and then blocks that channel.
- **The phone disconnects before unregistering its keyboard.** Doing both at once leaves Bluetooth stuck on the test phone.
- **The Mac shows the link code in a window, not an alert.** An alert opened at launch holds back the main queue, so the Mac could not answer the phone while the code is on screen.
- **The link code is in a file, not the keychain.** macOS ties a keychain item to one exact build of an app without an Apple team, so every update would break the link.
- **Linux gets a public key, not a shared secret.** The code is on a screen that others may see, and it would be enough to unlock. So it only links a phone, once.
- **Linux is not typed to.** Its lock screens open when logind says so, and the owner of a session may ask for that. So no password has to be on the phone, and any keyboard layout works.
- **The first computer keeps its old names on the phone.** Android Keystore cannot rename a key, so `Computer.secret` gives the first one the names from when there was only one.
- **The keyboard moves between Macs.** Android can be the keyboard of one computer at a time. It stays with the Mac used last, and starts to move when the fingerprint prompt for another one appears. `KeyboardMove` makes it leave the old Mac first, and `UnlockPolicy` lets the unlock wait up to 9 seconds for it. Not tried with two real Macs.
- **A Mac without the keyboard is still called**, if there are several, to know whether it is locked. If macOS does not answer such calls, it shows as not connected, and a tap on its card brings the keyboard there.
- **Unlocking the phone never unlocks the computer.** Each unlock needs its own tap and fingerprint.
