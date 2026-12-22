# Protocol

How the phone and the computer talk. The code is in `android/.../protocol/`, `mac/Sources/UnlatchCore/` and `linux/unlatch_core.py`. **Change them together**; the tests on all sides check the same example values.

## Connection

- Bluetooth Classic RFCOMM, service UUID `B44E88F0-5B36-46DE-A641-AF11D3086608`.
- The phone calls the computer: a Mac once the keyboard connection is up, Linux whenever it is not connected. Android insists on a paired device and an encrypted link, and the computer refuses devices that are not paired.
- One phone at a time. A new call replaces the old one.

## Messages

UTF-8 text, one message per line, ending in `\n`.

| From | Line | Meaning | Signed |
|---|---|---|---|
| Mac | `VERSION 1.2.3` | The Mac app's version. Sent once per connection, before the first `STATE`. Not sent by development builds | no |
| Mac | `STATE LOCKED` or `STATE UNLOCKED` | Sent after connecting, and whenever it changes | no |
| Phone | `VERSION 1.2.3` | The phone app's version. Sent once per connection, after the first `STATE`. Not sent by development builds, or by versions up to 1.1.0 | no |
| Phone | `CHECK <nonce>` | Are you locked right now? Sent after a fingerprint, and to check a new link code | no |
| Mac | `REPLY <nonce> LOCKED <signature>`, or `UNLOCKED` | The answer to that question | yes |
| Linux | `CHALLENGE <nonce> <challenge>` | What to sign to unlock it. Sent right before a `REPLY` that says `LOCKED` | no |
| Phone | `UNLOCK <nonce> <signature>` | Unlock now. Only to Linux | yes |

Linux also sends everything that the Mac does.

- Unsigned messages only change what the apps show, make them look for an update, or stop an unlock. They can never make the phone type, or a computer unlock.
- The nonce is a random UUID, used once.
- Unknown lines are ignored, so a new message does not break an older app.
- A line from the Mac must fit in one Bluetooth packet, which holds 127 bytes by default. The longest, `REPLY`, takes 117.

## Which versions work together

Two apps work together if the first number of their versions is the same. If it differs, the phone does not unlock the Mac, and both apps say which one needs an update.

- Raise the first number only when an older app can no longer understand the newer one.
- **Never change the `VERSION` line, the service UUID, or the order `VERSION`, `STATE`.** They are how an old app finds out that it is too old.
- An app that sends no version counts as working: a development build, or a Mac app up to 1.0.1.

## Link code and signature

The code is 16 characters from `ABCDEFGHJKLMNPQRSTUVWXYZ23456789`, which is 80 random bits. It is shown as `ABCD-EFGH-JKLM-NPQR`, and as a QR code containing `unlatch:ABCDEFGHJKLMNPQR`.

```
key       = SHA-256("unlatch-key-v1|" + code)
signature = hex(HMAC-SHA-256(key, "unlatch-reply-v1|" + nonce + "|" + "LOCKED" or "UNLOCKED"))
```

Example, for code `ABCDEFGHJKLMNPQR`, nonce `nonce-1` and `LOCKED`:
`d69c0b98143bdcecb66de7c37524b958997e57870fcfc3398d6c883b55141848`

## Unlocking Linux

The phone signs with a second key, which it keeps behind the fingerprint. It cannot be worked out from the first one.

```
unlock key = SHA-256("unlatch-unlock-key-v1|" + code)
signature  = hex(HMAC-SHA-256(unlock key, "unlatch-unlock-v1|" + nonce + "|" + challenge))
```

Example, for code `ABCDEFGHJKLMNPQR`, nonce `nonce-1` and challenge `challenge-1`:
`414afde68a28179546e314f43fb65cc1f439076a79ec3ff2e2315b10f0dadbd5`

The computer makes a new random challenge for every `CHECK`. It unlocks only if all of these are true, as tested in `linux/tests/test_core.py`:

- The signature matches.
- The challenge is the newest one, was made on this connection, and has not been answered before, rightly or wrongly.
- The answer came within 10 seconds.
- It is still locked.

## Checking a new link code

Before the phone saves a code, it sends `CHECK` with a nonce of its own and looks only at the signature. An answer signed with another code means that the code is wrong. This nonce never belongs to a fingerprint, so its answer cannot allow typing, as tested in `LinkCheckTest`. If no answer comes within 12 seconds, the user can still save the code unchecked.

## When the phone accepts an answer

All of these must be true, as tested in `UnlockPolicyTest`:

- The signature matches.
- The nonce is the one from the latest fingerprint, and has not been answered before.
- The answer says `LOCKED`.
- It came within 4 seconds of the question.
