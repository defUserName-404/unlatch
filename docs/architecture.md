# Architecture

Two apps that talk over Bluetooth. No server, no account.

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

## One unlock

1. The user taps Unlatch (notification, Quick Settings tile or app). `PromptActivity` asks for a fingerprint.
2. `UnlockService` asks `UnlockPolicy` for a new random question and sends `CHECK <nonce>`.
3. The Mac turns its screen on if needed, then answers with a signed `REPLY`.
4. `HelperAuth` checks the signature. `UnlockPolicy` checks that the answer belongs to this question, says "locked", and came within 4 seconds.
5. `PasswordVault` opens the password, and `HidKeyboard` clears the field, types it and presses Enter.
6. The Mac app reports `STATE UNLOCKED`. If that does not come within 10 seconds, the phone shows why.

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
| `unlock/` | The service that ties the rest together, the fingerprint screen, start after a restart | all of the above |
| `ui/` | Compose screens, without any logic of their own: `components/`, `home/`, `settings/`, `setup/`, `activity/` | `core`, `protocol`, `bluetooth.Keyboard` |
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

## Decisions worth knowing

- **The phone calls the Mac.** macOS 27 does not refresh its list of the phone's services while connected, so the Mac cannot find the app.
- **The Mac app offers a new channel each time it starts.** macOS holds on to calls that came while the app was not running, and then blocks that channel.
- **The phone disconnects before unregistering its keyboard.** Doing both at once leaves Bluetooth stuck on the test phone.
- **The Mac shows the link code in a window, not an alert.** An alert opened at launch holds back the main queue, so the Mac could not answer the phone while the code is on screen.
- **The link code is in a file, not the keychain.** macOS ties a keychain item to one exact build of an app without an Apple team, so every update would break the link.
- **Unlocking the phone never unlocks the Mac.** Each unlock needs its own tap and fingerprint.
