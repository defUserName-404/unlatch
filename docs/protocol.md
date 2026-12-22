# Protocol

How the two apps talk. The code is in `android/.../protocol/` and `mac/Sources/UnlatchCore/`. **Change both together**; the tests on both sides check the same example values.

## Connection

- Bluetooth Classic RFCOMM, service UUID `B44E88F0-5B36-46DE-A641-AF11D3086608`.
- The phone calls the Mac, once the keyboard connection is up. Android insists on a paired device and an encrypted link, and the Mac refuses devices that are not paired.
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

- Unsigned messages only change what the apps show, make them look for an update, or stop an unlock. They can never make the phone type.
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

## Checking a new link code

Before the phone saves a code, it sends `CHECK` with a nonce of its own and looks only at the signature. An answer signed with another code means that the code is wrong. This nonce never belongs to a fingerprint, so its answer cannot allow typing, as tested in `LinkCheckTest`. If no answer comes within 12 seconds, the user can still save the code unchecked.

## When the phone accepts an answer

All of these must be true, as tested in `UnlockPolicyTest`:

- The signature matches.
- The nonce is the one from the latest fingerprint, and has not been answered before.
- The answer says `LOCKED`.
- It came within 4 seconds of the question.
