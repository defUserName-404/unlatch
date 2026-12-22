"""What Unlatch says and decides on Linux. No D-Bus or Bluetooth, so all of it is tested.

Must match docs/protocol.md and android/.../protocol/.
"""

import hashlib
import hmac
import secrets

import unlatch_p256 as p256

ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"  # 32 letters, so no modulo bias
CODE_LENGTH = 16  # 80 random bits


def generate_code():
    return "".join(secrets.choice(ALPHABET) for _ in range(CODE_LENGTH))


def is_code(text):
    return len(text) == CODE_LENGTH and all(c in ALPHABET for c in text)


def grouped(code):
    return "-".join(code[i : i + 4] for i in range(0, len(code), 4))


def qr_text(code):
    return "unlatch:" + code


def _key(name, code):
    return hashlib.sha256(f"{name}|{code}".encode()).digest()


def _sign(key, text):
    return hmac.new(key, text.encode(), hashlib.sha256).hexdigest()


def reply_key(code):
    """What the phone knows this computer by after linking. It cannot unlock anything."""
    return _key("unlatch-key-v1", code)


def _word(locked):
    return "LOCKED" if locked else "UNLOCKED"


def sign_reply(key, nonce, locked):
    return _sign(key, f"unlatch-reply-v1|{nonce}|{_word(locked)}")


def sign_link(code, nonce, public):
    """What the phone must send to be linked: it has seen the code, and [public] is its own key."""
    return _sign(_key("unlatch-link-key-v1", code), f"unlatch-link-v1|{nonce}|{public}")


def sign_linked(code, nonce, public):
    """The answer, which shows the phone that this is the computer with the code."""
    return _sign(_key("unlatch-link-key-v1", code), f"unlatch-linked-v1|{nonce}|{public}")


def unlock_text(nonce, challenge):
    """What the phone must sign to unlock, with a key that never leaves it and opens only with a fingerprint."""
    return f"unlatch-unlock-v2|{nonce}|{challenge}"


class LineBuffer:
    """Bluetooth delivers arbitrary chunks; this turns them back into lines."""

    LIMIT = 1024

    def __init__(self):
        self._pending = b""

    def append(self, data):
        *lines, self._pending = (self._pending + data).split(b"\n")
        if len(self._pending) > self.LIMIT:
            self._pending = b""
        return [line.decode("utf-8", "replace") for line in lines]


def parse_version(text):
    """A version like 1.2.3 as numbers, or None. A suffix such as "-test" is dropped. Must behave like Version.swift."""
    parts = text.strip().split("-")[0].split(".")
    if len(parts) != 3 or not all(part and set(part) <= set("0123456789") for part in parts):
        return None
    return tuple(int(part) for part in parts)


def is_development(version):
    return version == (0, 0, 0)


def works_with(mine, theirs):
    """A new first number means that the apps no longer understand each other. Development builds work with all."""
    return mine[0] == theirs[0] or is_development(mine) or is_development(theirs)


class UnlockFlow:
    """This computer's half of linking and unlocking.

    Links only a phone that has seen the code on the screen, once. Unlocks only for a signed answer of the
    linked phone to this computer's own newest challenge.
    """

    CHALLENGE_SECONDS = 10

    def __init__(self, send, is_locked, unlock, phone, code, link, clock, version=None, new_challenge=lambda: secrets.token_hex(16)):
        self._send = send
        self._is_locked = is_locked
        self._unlock = unlock
        self._phone = phone  # The public key and reply key of the linked phone, or None. Read each time, so a change counts at once.
        self._code = code  # The code on the screen right now, or None.
        self._link = link  # Saves a public key and reply key, and uses the code up. False if that failed.
        self._clock = clock
        self._version = version
        self._new_challenge = new_challenge
        self._announced = None
        self._challenge = None
        self.phone_version = None  # What the phone on this connection says it has.

    def connected(self):
        self._announced = None
        self._challenge = None
        self.phone_version = None
        self.report_state()

    def report_state(self):
        """Says whether the screen is locked, if that changed or the phone has just connected."""
        locked = self._is_locked()
        if self._announced == locked:
            return
        if self._announced is None and self._version:
            self._send(f"VERSION {self._version}")
        self._announced = locked
        self._send(f"STATE {_word(locked)}")

    def received(self, line):
        """Returns what happened, for the log, or None. Unknown lines are ignored."""
        parts = line.split(" ")
        if len(parts) == 2 and parts[0] == "CHECK" and parts[1]:
            return self._answer(parts[1])
        if len(parts) == 3 and parts[0] == "UNLOCK":
            return self._unlock_asked(parts[1], parts[2])
        if len(parts) == 4 and parts[0] == "LINK" and parts[1]:
            return self._link_asked(*parts[1:])
        if len(parts) == 2 and parts[0] == "VERSION":
            self.phone_version = parse_version(parts[1]) or self.phone_version
        return None

    def _link_asked(self, nonce, public, signature):
        self._challenge = None
        code = self._code()
        # Not while locked: then nobody who may link a phone is looking at the code.
        right = (
            code is not None
            and not self._is_locked()
            and hmac.compare_digest(sign_link(code, nonce, public).encode(), signature.encode())
            and p256.read_point(public) is not None
        )
        if not right or not self._link(public, reply_key(code)):
            self._send(f"REFUSED {nonce}")
            return "Refused to link a phone"
        self._send(f"LINKED {nonce} {sign_linked(code, nonce, public)}")
        return "Linked a phone"

    def _answer(self, nonce):
        phone = self._phone()
        self._challenge = None
        if phone is None:
            return "Phone asked, but none is linked"
        locked = self._is_locked()
        if locked:
            challenge = self._new_challenge()
            self._challenge = (nonce, challenge, self._clock())
            self._send(f"CHALLENGE {nonce} {challenge}")  # First, so the phone has it when the reply comes.
        self._send(f"REPLY {nonce} {_word(locked)} {sign_reply(phone[1], nonce, locked)}")
        return f"Phone asked; answered {_word(locked).lower()}"

    def _unlock_asked(self, nonce, signature):
        waiting, self._challenge = self._challenge, None  # One try, right or wrong.
        phone = self._phone()
        if waiting is None or phone is None:
            return "Refused to unlock: nothing was asked"
        asked, challenge, at = waiting
        if nonce != asked or not 0 <= self._clock() - at <= self.CHALLENGE_SECONDS:
            return "Refused to unlock: too late"
        if not p256.verify(phone[0], unlock_text(nonce, challenge), signature):
            return "Refused to unlock: wrong signature"
        if not self._is_locked():
            return "Already unlocked"
        self._unlock()
        return "Told the desktop to unlock"


# A QR code of one fixed size (version 2, level L), which is enough for qr_text() and needs no library.
_SIZE = 25
_DATA_BYTES = 34
_CHECK_BYTES = 10


def _gf_multiply(a, b):
    result = 0
    while b:
        if b & 1:
            result ^= a
        a = (a << 1) ^ (0x11D if a & 0x80 else 0)
        b >>= 1
    return result


def _check_bytes(data):
    """Reed-Solomon."""
    divisor = [1]
    root = 1
    for _ in range(_CHECK_BYTES):
        product = divisor + [0]
        for i, value in enumerate(divisor):
            product[i + 1] ^= _gf_multiply(value, root)
        divisor = product
        root = _gf_multiply(root, 2)
    rest = list(data) + [0] * _CHECK_BYTES
    for i in range(len(data)):
        factor = rest[i]
        for j, value in enumerate(divisor):
            rest[i + j] ^= _gf_multiply(value, factor)
    return bytes(rest[-_CHECK_BYTES:])


def qr_matrix(text):
    """Rows of booleans, True for dark. Without the white border that every QR code needs."""
    raw = text.encode()
    if len(raw) > _DATA_BYTES - 2:
        raise ValueError("too long for this QR code")
    bits = f"0100{len(raw):08b}" + "".join(f"{b:08b}" for b in raw) + "0000"
    data = bytes(int(bits[i : i + 8], 2) for i in range(0, len(bits), 8))
    data += bytes([0xEC, 0x11] * _DATA_BYTES)[: _DATA_BYTES - len(data)]
    stream = "".join(f"{b:08b}" for b in data + _check_bytes(data)) + "0" * 7

    grid = [[None] * _SIZE for _ in range(_SIZE)]

    def square(row, column, size, dark):
        for r in range(size):
            for c in range(size):
                if 0 <= row + r < _SIZE and 0 <= column + c < _SIZE:
                    grid[row + r][column + c] = dark(max(abs(r - size // 2), abs(c - size // 2)))

    for row, column in ((0, 0), (0, _SIZE - 7), (_SIZE - 7, 0)):  # The three big corners, with a white edge.
        square(row - 1, column - 1, 9, lambda ring: ring not in (2, 4))
    square(16, 16, 5, lambda ring: ring != 1)
    for i in range(8, _SIZE - 8):
        grid[6][i] = grid[i][6] = i % 2 == 0

    format_bits = 0b111011111000100  # Level L, mask 0.
    for i in range(15):
        dark = bool(format_bits >> i & 1)
        grid[i if i < 6 else i + 1 if i < 8 else _SIZE - 15 + i][8] = dark
        grid[8][_SIZE - 1 - i if i < 8 else 7 if i == 8 else 14 - i] = dark
    grid[_SIZE - 8][8] = True

    position = 0
    upwards = True
    for right in (24, 22, 20, 18, 16, 14, 12, 10, 8, 5, 3, 1):
        for row in range(_SIZE - 1, -1, -1) if upwards else range(_SIZE):
            for column in (right, right - 1):
                if grid[row][column] is None:
                    grid[row][column] = (stream[position] == "1") != ((row + column) % 2 == 0)
                    position += 1
        upwards = not upwards
    return grid


def qr_pixels(text, scale=8):
    """A black and white picture with its border: the width, which is also the height, and 3 bytes per pixel."""
    border = 4
    line = [False] * (_SIZE + 2 * border)
    rows = [line] * border + [[False] * border + row + [False] * border for row in qr_matrix(text)] + [line] * border
    pixels = b"".join(b"".join((b"\0\0\0" if dark else b"\xff\xff\xff") * scale for dark in row) * scale for row in rows)
    return len(line) * scale, pixels
