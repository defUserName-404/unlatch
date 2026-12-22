import os
import sys
import unittest

sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), ".."))
import unlatch_core as core

CODE = "ABCDEFGHJKLMNPQR"


class LinkCodeTest(unittest.TestCase):
    def test_signatures_match_the_phone(self):
        """The same values are checked in the phone app's LinkCodeTest, so both sides must agree."""
        self.assertEqual("d69c0b98143bdcecb66de7c37524b958997e57870fcfc3398d6c883b55141848", core.sign_reply(CODE, "nonce-1", True))
        self.assertEqual("67ccf96f7ee501a0c97df837349b8cabaffb53857db134f7b6afde1f79e83c57", core.sign_reply(CODE, "nonce-1", False))
        self.assertEqual("414afde68a28179546e314f43fb65cc1f439076a79ec3ff2e2315b10f0dadbd5", core.sign_unlock(CODE, "nonce-1", "challenge-1"))

    def test_generated_codes(self):
        self.assertTrue(core.is_code(core.generate_code()))
        self.assertNotEqual(core.generate_code(), core.generate_code())
        self.assertFalse(core.is_code("ABCD"))
        self.assertEqual("ABCD-EFGH-JKLM-NPQR", core.grouped(CODE))


class QrTest(unittest.TestCase):
    def test_check_bytes(self):
        """The worked example for "HELLO WORLD", version 1-M."""
        data = bytes([32, 91, 11, 120, 209, 114, 220, 77, 67, 64, 236, 17, 236, 17, 236, 17])
        self.assertEqual(bytes([196, 35, 39, 119, 235, 215, 231, 226, 93, 23]), core._check_bytes(data))

    def test_picture(self):
        """Drawn once and read back with a QR reader. Also read in the phone app's QrReaderTest."""
        rows = ["".join("#" if dark else "." for dark in row) for row in core.qr_matrix(core.qr_text(CODE))]
        with open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "link-code.txt")) as file:
            self.assertEqual(file.read().split(), rows)

    def test_pixels(self):
        size, pixels = core.qr_pixels(core.qr_text(CODE), scale=2)
        self.assertEqual((66, 66 * 66 * 3), (size, len(pixels)))
        for row, line in enumerate(core.qr_matrix(core.qr_text(CODE))):
            for column, dark in enumerate(line):
                at = ((row + 4) * 2 * size + (column + 4) * 2) * 3
                self.assertEqual(b"\0\0\0" if dark else b"\xff\xff\xff", pixels[at : at + 3])

    def test_too_long(self):
        with self.assertRaises(ValueError):
            core.qr_matrix("x" * 33)


class LineBufferTest(unittest.TestCase):
    def test_chunks_become_lines(self):
        buffer = core.LineBuffer()
        self.assertEqual([], buffer.append(b"CHE"))
        self.assertEqual(["CHECK a", "x"], buffer.append(b"CK a\nx\ny"))
        self.assertEqual(["yz"], buffer.append(b"z\n"))

    def test_an_endless_line_is_dropped(self):
        buffer = core.LineBuffer()
        buffer.append(b"x" * 2000)
        self.assertEqual(["ok"], buffer.append(b"ok\n"))


class UnlockFlowTest(unittest.TestCase):
    def setUp(self):
        self.sent = []
        self.locked = True
        self.unlocks = 0
        self.now = 100.0
        self.code = CODE
        self.count = 0
        self.flow = core.UnlockFlow(
            self.sent.append, lambda: self.locked, self.unlock, lambda: self.code, lambda: self.now, "1.2.3", self.new_challenge
        )

    def unlock(self):
        self.unlocks += 1

    def new_challenge(self):
        self.count += 1
        return f"c{self.count}"

    def ask(self, nonce="n", challenge="c1", code=CODE):
        return self.flow.received(f"UNLOCK {nonce} {core.sign_unlock(code, nonce, challenge)}")

    def test_says_the_state_once(self):
        self.flow.connected()
        self.flow.report_state()
        self.locked = False
        self.flow.report_state()
        self.assertEqual(["VERSION 1.2.3", "STATE LOCKED", "STATE UNLOCKED"], self.sent)

    def test_unlocks_once_for_a_signed_answer(self):
        self.flow.received("CHECK n")
        self.assertEqual(["CHALLENGE n c1", f"REPLY n LOCKED {core.sign_reply(CODE, 'n', True)}"], self.sent)
        self.ask()
        self.assertEqual(1, self.unlocks)
        self.ask()
        self.assertEqual(1, self.unlocks, "same answer again")

    def test_never_unlocks_without_a_challenge(self):
        self.ask()
        self.locked = False
        self.flow.received("CHECK n")
        self.assertEqual([f"REPLY n UNLOCKED {core.sign_reply(CODE, 'n', False)}"], self.sent)
        self.locked = True
        self.ask()
        self.assertEqual(0, self.unlocks)

    def test_refuses_wrong_answers(self):
        for wrong in (
            dict(code="ABCDEFGHJKLMNPQS"),
            dict(challenge="c0"),
            dict(nonce="other"),
        ):
            self.count = 0
            self.flow.received("CHECK n")
            self.ask(**wrong)
            self.ask()  # A wrong answer uses the challenge up.
        self.flow.received("CHECK n")
        self.flow.received(f"UNLOCK n {core.sign_reply(CODE, 'n', True)}")
        self.flow.received("CHECK n")
        self.flow.received("UNLOCK n é")
        self.assertEqual(0, self.unlocks)

    def test_refuses_late_answers(self):
        self.flow.received("CHECK n")
        self.now += 10.1
        self.ask()
        self.assertEqual(0, self.unlocks)

    def test_only_the_newest_challenge_counts(self):
        self.flow.received("CHECK n")
        self.flow.received("CHECK n")
        self.ask(challenge="c1")
        self.assertEqual(0, self.unlocks)

    def test_a_new_connection_forgets_the_challenge(self):
        self.flow.received("CHECK n")
        self.flow.connected()
        self.ask()
        self.assertEqual(0, self.unlocks)

    def test_does_nothing_if_already_unlocked(self):
        self.flow.received("CHECK n")
        self.locked = False
        self.ask()
        self.assertEqual(0, self.unlocks)

    def test_says_nothing_without_a_code(self):
        self.code = None
        self.flow.received("CHECK n")
        self.assertEqual([], self.sent)

    def test_ignores_everything_else(self):
        for line in ("", "CHECK", "CHECK ", "CHECK a b", "UNLOCK", "UNLOCK n", "VERSION 1.2.3", "unlock n x"):
            self.assertIsNone(self.flow.received(line))
        self.assertEqual([], self.sent)


if __name__ == "__main__":
    unittest.main()
