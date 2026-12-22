# Releasing and updating

## Make a release

Once per clone:

```sh
git config core.hooksPath .githooks
```

Then, for each release:

```sh
git tag v1.2.3
git push origin v1.2.3
```

The push runs `scripts/release.sh` on this Mac. It builds, tests and signs everything from exactly that tag. If anything fails, the tag is not pushed. Otherwise the release appears on GitHub shortly after, with:

| File | Used by |
|---|---|
| `Unlatch.apk` | Phone |
| `Unlatch-mac.zip` | Mac |
| `Unlatch-linux.tar.gz` | Linux |
| `Unlatch-linux.tar.gz.sig` | Linux, to check that an update is genuine |
| `version.txt` | All three, to see whether there is something new |

Logs are in `build/release/<tag>/`.

- The first number says which apps work together. Raise it only for a breaking change: until both apps have the update, unlocking stops. See [protocol.md](protocol.md#which-versions-work-together).
- Minor and patch numbers go up to 99, because Android needs a single growing number.
- A tag such as `v1.2.3-test` becomes a pre-release, which the apps ignore. Anyone who installs it by hand does **not** get `v1.2.3` later, because the apps see the same number. Use a higher number for the real release.
- All apps always get the same version, even if only one changed.

## Signing keys

They are in `~/.unlatch-release`, and their password is in the login keychain under `unlatch-release`. **Back up both.** Without them, no new version can be installed over an old one.

| File | What it is |
|---|---|
| `android.jks` | Signs the phone app |
| `mac.keychain-db`, `mac.crt` | Sign the Mac app |
| `linux.pem` | Signs the Linux download. Its public half is in `linux/unlatch_update.py` |
| `env` | Sets `JAVA_HOME` and `ANDROID_HOME` for the build |

You also need the `gh` command, signed in.

## How the apps update

Each app asks GitHub by itself.

| | Mac | Linux | Phone |
|---|---|---|---|
| When | Every 6 hours, while unlocked | Every 6 hours, while unlocked | At most every 12 hours, when the Mac unlocks or connects unlocked, or when you open the app |
| By hand | **Check for Updates…** in the menu | **Check for updates** in the window | **Settings > Check for updates** |
| Installing | By itself, then reopens. Never while locked | By itself, then the service restarts. Never while locked, except by hand | By itself if Android allows it. Otherwise the home screen and a quiet notification ask for a tap |
| If GitHub cannot be reached | Again after 10 minutes | Again after 10 minutes | Again after the next unlock |
| If downloading or installing fails | Download: 10 minutes. Install: 6 hours | Download: 10 minutes. Install: 6 hours | 12 hours, or tap **Try again** |

Linux runs the `install.sh` of the new release with `--update`. Keep that working: it is how every installed copy moves on.

**One app tells the other.** When the phone connects, the computer's app says which version it is. If that is newer than the phone app, the phone looks for the update right away instead of waiting for its 12 hours. The other way round, the phone says its version too, and the computer looks right away if it is unlocked.

The Mac must be newer than 1.0.1 for the first, and both apps newer than 1.1.0 for the second. Older apps ignore the message.

**If the first number differs**, the phone's home screen shows an update as the main thing to do, or says to update the Mac. Apps up to 1.1.0 cannot show this, so make at least one ordinary release after 1.1.0, and give it time to spread, before the first breaking one.
