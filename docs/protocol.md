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
| Phone | `CHECK <nonce>` | Are you locked right now? Sent after a fingerprint | no |
| Mac | `REPLY <nonce> LOCKED <signature>`, or `UNLOCKED` | The answer to that question | yes |

- Unsigned messages only change what the phone shows, or make it look for an update. They can never make it type.
- The nonce is a random UUID, used once.
- Unknown lines are ignored, so a new message does not break an older app.
- A line from the Mac must fit in one Bluetooth packet, which holds 127 bytes by default. The longest, `REPLY`, takes 117.

## Link code and signature

The code is 16 characters from `ABCDEFGHJKLMNPQRSTUVWXYZ23456789`, which is 80 random bits. It is shown as `ABCD-EFGH-JKLM-NPQR`, and as a QR code containing `unlatch:ABCDEFGHJKLMNPQR`.

```
key       = SHA-256("unlatch-key-v1|" + code)
signature = hex(HMAC-SHA-256(key, "unlatch-reply-v1|" + nonce + "|" + "LOCKED" or "UNLOCKED"))
```

Example, for code `ABCDEFGHJKLMNPQR`, nonce `nonce-1` and `LOCKED`:
`d69c0b98143bdcecb66de7c37524b958997e57870fcfc3398d6c883b55141848`

## When the phone accepts an answer

All of these must be true, as tested in `UnlockPolicyTest`:

- The signature matches.
- The nonce is the one from the latest fingerprint, and has not been answered before.
- The answer says `LOCKED`.
- It came within 4 seconds of the question.
