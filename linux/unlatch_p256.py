"""Checks ECDSA signatures with SHA-256 on the curve P-256, as made by Android Keystore.

Python has no such check of its own, and this way nothing has to be installed. It only ever handles public
values, so it does not matter that its timing depends on them. Never use it to sign.
"""

import hashlib

P = 0xFFFFFFFF00000001000000000000000000000000FFFFFFFFFFFFFFFFFFFFFFFF
N = 0xFFFFFFFF00000000FFFFFFFFFFFFFFFFBCE6FAADA7179E84F3B9CAC2FC632551
B = 0x5AC635D8AA3A93E7B3EBBD55769886BC651D06B0CC53B0F63BCE3C3E27D2604B
G = (
    0x6B17D1F2E12C4247F8BCE6E563A440F277037D812DEB33A0F4A13945D898C296,
    0x4FE342E2FE1A7F9B8EE7EB4A7C0F9E162BCE33576B315ECECBB6406837BF51F5,
)


def _hex(text):
    """The bytes, or None. Only the one way of writing them that the phone uses."""
    if len(text) % 2 or any(c not in "0123456789abcdef" for c in text):
        return None
    return bytes.fromhex(text)


def read_point(public):
    """The point in 04 | x | y, in hex, or None if it is not a point on the curve."""
    data = _hex(public)
    if data is None or len(data) != 65 or data[0] != 4:
        return None
    x, y = int.from_bytes(data[1:33], "big"), int.from_bytes(data[33:], "big")
    if x >= P or y >= P or (y * y - (x * x * x - 3 * x + B)) % P != 0:
        return None
    return x, y


def _read_signature(signature):
    """The numbers r and s from their DER form in hex, or None if it is not exactly that."""
    data = _hex(signature)
    if data is None or len(data) < 2 or data[0] != 0x30 or data[1] != len(data) - 2 or data[1] > 127:
        return None
    numbers, at = [], 2
    for _ in range(2):
        if len(data) < at + 2 or data[at] != 2:
            return None
        size = data[at + 1]
        part = data[at + 2 : at + 2 + size]
        if not size or len(part) != size or part[0] > 127 or (size > 1 and part[0] == 0 and part[1] < 128):
            return None
        numbers.append(int.from_bytes(part, "big"))
        at += 2 + size
    return numbers if at == len(data) and all(0 < number < N for number in numbers) else None


def _add(a, b):
    """The sum of two points. None is the point at infinity."""
    if a is None or b is None:
        return a or b
    if a[0] == b[0]:
        if (a[1] + b[1]) % P == 0:
            return None
        slope = 3 * (a[0] * a[0] - 1) * pow(2 * a[1], -1, P)
    else:
        slope = (b[1] - a[1]) * pow(b[0] - a[0], -1, P)
    x = (slope * slope - a[0] - b[0]) % P
    return x, (slope * (a[0] - x) - a[1]) % P


def verify(public, text, signature):
    """True only if [signature] was made for [text], or bytes, with the private key that belongs to [public]."""
    point, numbers = read_point(public), _read_signature(signature)
    if point is None or numbers is None:
        return False
    r, s = numbers
    digest = int.from_bytes(hashlib.sha256(text.encode() if isinstance(text, str) else text).digest(), "big")
    inverse = pow(s, -1, N)
    first, second = digest * inverse % N, r * inverse % N
    both, total = _add(G, point), None
    for bit in range(255, -1, -1):
        total = _add(total, total)
        one, two = first >> bit & 1, second >> bit & 1
        if one or two:
            total = _add(total, both if one and two else G if one else point)
    return total is not None and total[0] % N == r
