# Security

## Where the secrets are

| Secret | Where | Protected by |
|---|---|---|
| Mac password | Phone, app storage | AES-256-GCM with a key in Android Keystore. The key opens for 15 seconds after a fingerprint, and is destroyed when a new fingerprint is enrolled |
| Link key | Phone, Android Keystore | Can be used to check signatures, but not read |
| Unlock key, only for Linux | Phone, Android Keystore | Made there, and never leaves it. Opens for 15 seconds after a fingerprint, and is destroyed when a new fingerprint is enrolled |
| Link code | Mac, `~/Library/Application Support/Unlatch/link-code` | Readable only by your user account |
| Link code | Linux, in memory (`$XDG_RUNTIME_DIR`) | Works once, for 10 minutes, while its window is open. Readable only by your user account |
| The linked phone | Linux, `~/.config/unlatch/phone.json` | Not secret enough to unlock anything: the public half of the unlock key, and the key for the computer's own answers |
| Release signing keys | The developer's Mac, `~/.unlatch-release` | See [releasing.md](releasing.md) |

Removing a computer in the phone app deletes its password and keys from the phone.

The password is never logged, backed up or sent to the Mac app. On the phone, the screens for the password and link code cannot be captured in release builds.

## What it protects against

- **Another device pretending to be your Mac.** The phone types only to a paired Mac that you chose, and only after that same Mac gave an answer signed with its link code. Each computer has its own link code and password.
- **A wrong link code.** The phone saves a new code only after the computer has proved that it has the same one. For a Mac, you can choose to save it unchecked.
- **Recorded messages played again.** Every question is new and is answered once.
- **Typing the password into an open app.** The phone types only after the Mac has just said it is locked.
- **Unlocking more than you meant to.** One fingerprint unlocks one computer, also if several are locked.
- **A fake update.** Android accepts only an app signed with the same key. The Mac app checks the same thing before replacing itself, and the Linux app checks the download against a public key that it came with. None installs an older version.
- **A new fingerprint added by someone who knows your phone's PIN** does not open the password, because it destroys the key.

## What is different on Linux

- **The link code cannot unlock.** It only links a phone, once. A picture of it, or a copy of the files on the computer, is of no use afterwards. Unlocking needs the key inside your phone, and your fingerprint.
- **Only the linked phone may call.** Other paired devices are refused, and are not told whether the screen is locked.
- **Someone at your unlocked computer can link their own phone.** It then takes the place of yours, which stops working, so you would notice. Lock the screen when you leave. The Unlatch window names the linked phone and can remove it.
- **Any program that runs as you can unlock the screen.** That is how Linux works, with or without Unlatch.
- **No password is involved**, on the phone or over Bluetooth.
- **The first install is not checked.** Only updates are. What you download and run by hand is as trustworthy as GitHub and your connection to it.

## What it does not protect against

- **Someone who can unlock your phone with a fingerprint** can unlock your computer.
- **Weak Bluetooth.** The Mac password travels as key presses, protected by Bluetooth's own encryption, as with any wireless keyboard.
- **Malware on your Mac account.** It can read the link code, and then answer "locked" when the Mac is not.
- **A very short gap.** If the Mac is unlocked another way in the moment between its answer and the typing, the password goes to whatever app is in front.

## Permissions

| App | Permission | Why |
|---|---|---|
| Phone | Bluetooth | Keyboard and text channel |
| Phone | Notifications | Status, and messages when an unlock fails |
| Phone | Camera | Only while scanning the link code. Pictures are not stored |
| Phone | Internet, install apps | Only for updates from this repository |
| Phone | Run at startup | Starts again after a restart, if it was on |
| Mac | Bluetooth | Talking to the phone |
| Linux | None beyond your own account | It asks BlueZ and logind, which allow this to every user for their own session |

The Mac app needs no Accessibility, Screen Recording or Full Disk Access permission.

Looking for updates contacts GitHub, which sees your IP address, as with any download. Nothing else leaves either device.
