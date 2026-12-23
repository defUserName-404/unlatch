# Troubleshooting

Start with the card at the top of the phone app, and **Settings > Activity** for what happened recently. Tap **Problems** there to see only what went wrong.

**Jump to:** [What the phone says](#what-the-phone-says) · [After a failed unlock](#messages-after-a-failed-unlock) · [When linking](#messages-when-linking) · [Linux](#linux) · [Other questions](#other-questions) · [Install guide](install.md)

## What the phone says

| Status | What to do |
|---|---|
| Bluetooth is off | Turn it on |
| Bluetooth is stuck | Turn the phone's Bluetooth off and on. This can happen if the app was removed or replaced while connected |
| Not connected | Tap the card. If it does not help, check that it is awake, near, and has Bluetooth on. If it stays, check that the phone and computer are still paired. On Linux, also check `systemctl --user status unlatch`, and that its window names this phone. If not, link it again |
| Open Unlatch on it | Open Unlatch on the Mac. If it is open, turn the **Mac's** Bluetooth off and on |
| Link code needed | In the Mac's menu choose **Show Link Code…**, then scan it. On Linux, open Unlatch from your apps, and choose **Link a phone again…** if it shows no code |
| Password needed | Save your Mac password in the app |
| Bluetooth not allowed | Tap the card and allow it. Android calls it Nearby devices |
| Almost ready | Setup is not finished. Tap the card to go on |
| Update needed | The app on the computer is too new for this phone app. Tap **Update now** |
| Update your computer | The phone app is too new for it. In the Mac's menu choose **Check for Updates…**. On Linux, open Unlatch and click **Check for updates**. Without that button, download the new file and run `./install.sh` again |
| Off | Tap the card, or turn on **Use Unlatch** in **Settings**. If it goes off again, allow Bluetooth for Unlatch in the phone's settings |

## Messages after a failed unlock

Shown at the top of the phone app until the next try, and as a notification.

| Message | Why |
|---|---|
| Computer did not unlock | Mac: the password was typed, but it is still locked. If it repeats, save the password again. Linux: the desktop did not react. See below |
| Your computer did not answer | The connection dropped, or the answer came too late. Try again |
| Could not reach your Mac | With several Macs, the keyboard did not get there in time. Tap that Mac on the home screen, wait until it is connected, and try again |
| Fingerprint expired | The computer took too long to answer. Try again |
| Caps Lock is on | Turn it off on the Mac |
| Link your computer again | It has a new link code, or, with Linux, a fingerprint was added to the phone, which destroys the key on purpose. Scan the code again |
| No Mac password saved | Save it in the app |
| Save your Mac password again | A fingerprint was added to the phone, which destroys the saved password on purpose |

## Messages when linking

| Message | What to do |
|---|---|
| Your computer has a different code | Compare it with **Show Link Code…** in the Mac's menu |
| Your computer refused this code | Linux takes each code once, for 10 minutes, while its window is open and the screen is not locked. Use the one it shows now |
| This phone could not save the code | Linux needs a fingerprint enrolled on the phone |
| Your computer did not answer | Open Unlatch on the Mac and keep it near. With version 1.2.0 or older on the Mac, also close the window with the code. You can use the code without checking it: a wrong one shows up at the first unlock |

## Linux

- **What happened?** `journalctl --user -u unlatch` lists every question and answer.
- **It says "Told the desktop to unlock", but nothing happens.** Lock the screen, then run `loginctl unlock-session` with your session's number from `loginctl`, for example over SSH. If that does not open it either, this lock screen does not support it.
- **The phone always says that the computer is unlocked.** The desktop does not tell logind that it is locked. GNOME and KDE Plasma do.
- **The window says that Unlatch is not running.** `systemctl --user restart unlatch` starts it, and the journal above says why it stopped.

## Other questions

- **It does not work after a restart of the Mac.** FileVault needs the password typed by hand once.
- **My password is refused when saving.** It has a character that is not on a US keyboard. The Mac must also use a layout where the keys match the US one.
- **macOS does not open the app.** Apple has not checked it. Go to System Settings > Privacy & Security and choose **Open Anyway**.
- **I want to remove the phone app.** Turn off **Use Unlatch** in its **Settings** first. Otherwise Bluetooth can get stuck.
- **The phone app says "Update not installed".** Tap **Try again**. If it repeats, look at the reason in **Settings > Activity**.
- **The Mac app cannot update.** Move it to your Applications folder and open it from there.
- **The Linux app does not update.** Its window says why after **Check for updates**, and so does `journalctl --user -u unlatch`. A development build never updates itself.
