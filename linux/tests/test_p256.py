import os
import sys
import unittest

sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), ".."))
import unlatch_p256 as p256

# RFC 6979, A.2.5: the key, and its signatures with SHA-256.
X = "60fed4ba255a9d31c961eb74c6356d68c049b8923b61fa6ce669622e60f29fb6"
Y = "7903fe1008b8bc99a41ae9e95628bc64f2f1b20c2d7e9f5177a3c294d4462299"
PUBLIC = "04" + X + Y
SAMPLE = (
    0xEFD48B2AACB6A8FD1140DD9CD45E81D69D2C877B56AAF991C34D0EA84EAF3716,
    0xF7CB1C942D657C41D436C7A1B6E29F65F3E900DBB9AFF4064DC4AB2F843ACDA8,
)
TEST = (
    0xF1ABB023518351CD71D881567B1EA663ED3EFCF6C5132B354F28D3B0B7D38367,
    0x019F4113742A2B14BD25926B49C649155F267E60D3814B4C0CC84250E46F0083,
)


def der(r, s):
    parts = [n.to_bytes(n.bit_length() // 8 + 1, "big") for n in (r, s)]
    body = b"".join(bytes([2, len(part)]) + part for part in parts)
    return (bytes([0x30, len(body)]) + body).hex()


class VerifyTest(unittest.TestCase):
    def test_the_examples_of_the_standard(self):
        self.assertTrue(p256.verify(PUBLIC, "sample", der(*SAMPLE)))
        self.assertTrue(p256.verify(PUBLIC, "test", der(*TEST)))

    def test_nothing_else(self):
        r, s = SAMPLE
        self.assertFalse(p256.verify(PUBLIC, "Sample", der(r, s)), "another text")
        self.assertFalse(p256.verify(PUBLIC, "sample", der(*TEST)), "another signature")
        self.assertFalse(p256.verify("04%064x%064x" % p256.G, "sample", der(r, s)), "another key")
        for wrong in ((s, r), (r + 1, s), (r, s + 1), (0, 0), (0, s), (r, 0), (1, 1), (p256.N, s), (r, p256.N), (r + p256.N, s), (r, s + p256.N)):
            self.assertFalse(p256.verify(PUBLIC, "sample", der(*wrong)), wrong)

    def test_only_one_way_to_write_a_signature(self):
        good = der(*SAMPLE)
        body = good[4:]
        for wrong in ("", "30", good[:-2], good + "00", good.upper(), " " + good, "31" + good[2:], "308146" + body, "é" * 8, "zz", "3000", "30020200", "3003020100"):
            self.assertFalse(p256.verify(PUBLIC, "sample", wrong), wrong)

    def test_only_points_on_the_curve(self):
        self.assertIsNotNone(p256.read_point(PUBLIC))
        for wrong in ("", "04", "04" + X, "02" + X, "04" + Y + X, "04" + "0" * 128, "04" + "f" * 128, "00", PUBLIC + "00", PUBLIC.upper()):
            self.assertIsNone(p256.read_point(wrong), wrong)

    def test_the_numbers_of_the_curve(self):
        self.assertIsNotNone(p256.read_point("04%064x%064x" % p256.G))
        total, step = None, p256.G
        for bit in range(256):
            if (p256.N - 1) >> bit & 1:
                total = p256._add(total, step)
            step = p256._add(step, step)
        self.assertEqual((p256.G[0], p256.P - p256.G[1]), total)
        self.assertIsNone(p256._add(total, p256.G))


if __name__ == "__main__":
    unittest.main()
