# Troubleshooting

Start with the status at the top of the phone app, and **Settings > Activity** for what happened recently.

## What the phone says

| Status | What to do |
|---|---|
| Bluetooth is off | Turn it on |
| Bluetooth is stuck | Turn the phone's Bluetooth off and on. This can happen if the app was removed or replaced while connected |
| Mac not connected | Check that the Mac is awake, near, and has Bluetooth on. If it stays, check that the phone and Mac are still paired |
| Waiting for the Mac app | Open Unlatch on the Mac. If it is open, turn the **Mac's** Bluetooth off and on |
| Link code needed | In the Mac's menu choose **Show Link Code…**, then scan it |
| Password needed | Save your Mac password in the app |
| Update needed | The Mac app is too new for this phone app. Tap **Update now** |
| Update your Mac app | The phone app is too new for the Mac app. In the Mac's menu choose **Check for Updates…** |
| Off | Turn on **Use Unlatch**. If it goes off again, allow Bluetooth for Unlatch in the phone's settings |

## Messages after a failed unlock

Shown at the top of the phone app until the next try, and as a notification.

| Message | Why |
|---|---|
| Mac did not unlock | The password was typed, but the Mac is still locked. If it repeats, save the password again |
| Your Mac did not answer | The connection dropped, or the answer came too late. Try again |
| Fingerprint expired | The Mac took too long to answer. Try again |
| Caps Lock is on | Turn it off on the Mac |
| Link your Mac again | The Mac has a new link code. Scan it again |
| No Mac password saved | Save it in the app |
| Save your Mac password again | A fingerprint was added to the phone, which destroys the saved password on purpose |

## Messages when linking

| Message | What to do |
|---|---|
| Your Mac has a different code | Compare it with **Show Link Code…** in the Mac's menu |
| Your Mac did not answer | Open Unlatch on the Mac and keep it near. With version 1.2.0 or older on the Mac, also close the window with the code. You can use the code without checking it: a wrong one shows up at the first unlock |

## Other questions

- **It does not work after a restart of the Mac.** FileVault needs the password typed by hand once.
- **My password is refused when saving.** It has a character that is not on a US keyboard. The Mac must also use a layout where the keys match the US one.
- **macOS does not open the app.** Apple has not checked it. Go to System Settings > Privacy & Security and choose **Open Anyway**.
- **I want to remove the phone app.** Turn off **Use Unlatch** in it first. Otherwise Bluetooth can get stuck.
- **The phone app says "Update not installed".** Tap **Try again**. If it repeats, look at the reason in **Settings > Activity**.
- **The Mac app cannot update.** Move it to your Applications folder and open it from there.
