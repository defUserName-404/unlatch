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

The push runs `scripts/release.sh` on this Mac. It builds, tests and signs both apps from exactly that tag. If anything fails, the tag is not pushed. Otherwise the release appears on GitHub shortly after, with:

| File | Used by |
|---|---|
| `Unlatch.apk` | Phone |
| `Unlatch-mac.zip` | Mac |
| `version.txt` | Both, to see whether there is something new |

Logs are in `build/release/<tag>/`.

- Minor and patch numbers go up to 99, because Android needs a single growing number.
- A tag such as `v1.2.3-test` becomes a pre-release, which the apps ignore. Anyone who installs it by hand does **not** get `v1.2.3` later, because the apps see the same number. Use a higher number for the real release.
- Both apps always get the same version, even if only one changed.

## Signing keys

They are in `~/.unlatch-release`, and their password is in the login keychain under `unlatch-release`. **Back up both.** Without them, no new version can be installed over an old one.

| File | What it is |
|---|---|
| `android.jks` | Signs the phone app |
| `mac.keychain-db`, `mac.crt` | Sign the Mac app |
| `env` | Sets `JAVA_HOME` and `ANDROID_HOME` for the build |

You also need the `gh` command, signed in.

## How the apps update

Each app asks GitHub by itself.

| | Mac | Phone |
|---|---|---|
| When | Every 6 hours, while unlocked | At most every 12 hours, when the Mac unlocks or connects unlocked |
| By hand | **Check for Updates…** in the menu | Tap **Updates** |
| Installing | By itself, then reopens. Never while locked | By itself if Android allows it. Otherwise a quiet notification asks for a tap |
| If GitHub cannot be reached | Again after 10 minutes | Again after the next unlock |
| If downloading or installing fails | Download: 10 minutes. Install: 6 hours | 12 hours, or tap **Updates** |

**One app tells the other.** When the phone connects, the Mac app says which version it is. If that is newer than the phone app, the phone looks for the update right away instead of waiting for its 12 hours. The other way round, the Mac finds out within 6 hours.

Both apps must be newer than 1.0.1 for this. Older phone apps ignore the message.
