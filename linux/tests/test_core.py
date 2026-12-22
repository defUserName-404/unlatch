import os
import sys
import unittest

sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), ".."))
import unlatch_core as core
import unlatch_p256 as p256

CODE = "ABCDEFGHJKLMNPQR"
KEY = core.reply_key(CODE)

# The example key of RFC 6979, A.2.5, and its signature of core.unlock_text("nonce-1", "challenge-1").
PUBLIC = (
    "0460fed4ba255a9d31c961eb74c6356d68c049b8923b61fa6ce669622e60f29fb6"
    "7903fe1008b8bc99a41ae9e95628bc64f2f1b20c2d7e9f5177a3c294d4462299"
)
SIGNED = "3045022100aa5b0c15cd95897fa80eef7ba6d582c7ed143fed15f00283625a02f847e7911c02207bf2537563cf103c22aec5466e338c82996c2bf3108319fb5bf7f01594af9829"


class LinkCodeTest(unittest.TestCase):
    def test_signatures_match_the_phone(self):
        """The same values are checked in the phone app's LinkCodeTest, so both sides must agree."""
        self.assertEqual("d69c0b98143bdcecb66de7c37524b958997e57870fcfc3398d6c883b55141848", core.sign_reply(KEY, "nonce-1", True))
        self.assertEqual("67ccf96f7ee501a0c97df837349b8cabaffb53857db134f7b6afde1f79e83c57", core.sign_reply(KEY, "nonce-1", False))
        self.assertEqual("0255632cb10f3ff4125ea1643c91b7050e49d955c4e5840d9f5f719fe386b57c", core.sign_link(CODE, "nonce-1", PUBLIC))
        self.assertEqual("469432d16289c0dcf34d71efc5aee948e30d770107959d3ba66fd2bd2ab16fb0", core.sign_linked(CODE, "nonce-1", PUBLIC))
        self.assertEqual("unlatch-unlock-v2|nonce-1|challenge-1", core.unlock_text("nonce-1", "challenge-1"))
        self.assertTrue(p256.verify(PUBLIC, core.unlock_text("nonce-1", "challenge-1"), SIGNED))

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


class FlowTest(unittest.TestCase):
    def setUp(self):
        self.sent = []
        self.locked = True
        self.unlocks = 0
        self.now = 100.0
        self.phone = (PUBLIC, KEY)
        self.code = None
        self.saves = True
        self.flow = core.UnlockFlow(
            self.sent.append, lambda: self.locked, self.unlock, lambda: self.phone, lambda: self.code, self.link,
            lambda: self.now, "1.2.3", self.new_challenge,
        )

    def unlock(self):
        self.unlocks += 1

    def link(self, public, reply):
        if self.saves:
            self.phone, self.code = (public, reply), None
        return self.saves

    def new_challenge(self):
        return "challenge-1"


class PhoneVersionTest(FlowTest):
    def test_keeps_what_the_phone_says_for_this_connection(self):
        self.assertIsNone(self.flow.phone_version)
        self.flow.received("VERSION 2.1.0")
        self.flow.received("VERSION nonsense")
        self.assertEqual((2, 1, 0), self.flow.phone_version)
        self.flow.connected()
        self.assertIsNone(self.flow.phone_version)


class UnlockTest(FlowTest):
    def ask(self, nonce="nonce-1", signature=SIGNED):
        return self.flow.received(f"UNLOCK {nonce} {signature}")

    def test_says_the_state_once(self):
        self.flow.connected()
        self.flow.report_state()
        self.locked = False
        self.flow.report_state()
        self.assertEqual(["VERSION 1.2.3", "STATE LOCKED", "STATE UNLOCKED"], self.sent)

    def test_unlocks_once_for_a_signed_answer(self):
        self.flow.received("CHECK nonce-1")
        self.assertEqual(["CHALLENGE nonce-1 challenge-1", f"REPLY nonce-1 LOCKED {core.sign_reply(KEY, 'nonce-1', True)}"], self.sent)
        self.ask()
        self.assertEqual(1, self.unlocks)
        self.ask()
        self.assertEqual(1, self.unlocks, "same answer again")

    def test_never_unlocks_without_a_challenge(self):
        self.ask()
        self.locked = False
        self.flow.received("CHECK nonce-1")
        self.assertEqual([f"REPLY nonce-1 UNLOCKED {core.sign_reply(KEY, 'nonce-1', False)}"], self.sent)
        self.locked = True
        self.ask()
        self.assertEqual(0, self.unlocks)

    def test_a_wrong_answer_uses_the_challenge_up(self):
        for wrong in (dict(nonce="other"), dict(signature=SIGNED[:-1] + "0"), dict(signature=""), dict(signature="é")):
            self.flow.received("CHECK nonce-1")
            self.ask(**wrong)
            self.ask()
        self.assertEqual(0, self.unlocks)

    def test_a_signature_for_another_challenge_does_not_unlock(self):
        self.flow._new_challenge = lambda: "challenge-2"
        self.flow.received("CHECK nonce-1")
        self.ask()
        self.assertEqual(0, self.unlocks)

    def test_knowing_the_code_does_not_unlock(self):
        """Whoever has seen the code can make all of these."""
        for signature in (
            core.sign_reply(KEY, "nonce-1", True),
            core.sign_link(CODE, "nonce-1", PUBLIC),
            core._sign(core._key("unlatch-unlock-key-v1", CODE), "unlatch-unlock-v1|nonce-1|challenge-1"),  # Enough in test versions.
        ):
            self.flow.received("CHECK nonce-1")
            self.ask(signature=signature)
        self.assertEqual(0, self.unlocks)

    def test_refuses_late_answers(self):
        self.flow.received("CHECK nonce-1")
        self.now += 10.1
        self.ask()
        self.assertEqual(0, self.unlocks)

    def test_a_new_connection_forgets_the_challenge(self):
        self.flow.received("CHECK nonce-1")
        self.flow.connected()
        self.ask()
        self.assertEqual(0, self.unlocks)

    def test_does_nothing_if_already_unlocked(self):
        self.flow.received("CHECK nonce-1")
        self.locked = False
        self.ask()
        self.assertEqual(0, self.unlocks)

    def test_a_removed_phone_cannot_unlock(self):
        self.flow.received("CHECK nonce-1")
        self.phone = None
        self.ask()
        self.assertEqual(0, self.unlocks)

    def test_says_nothing_without_a_phone(self):
        self.phone = None
        self.flow.received("CHECK nonce-1")
        self.assertEqual([], self.sent)

    def test_ignores_everything_else(self):
        for line in ("", "CHECK", "CHECK ", "CHECK a b", "UNLOCK", "UNLOCK n", "LINK", "LINK n k", "LINK n k s x", "VERSION 1.2.3", "unlock n x"):
            self.assertIsNone(self.flow.received(line))
        self.assertEqual([], self.sent)


class LinkTest(FlowTest):
    def setUp(self):
        super().setUp()
        self.phone, self.code, self.locked = None, CODE, False

    def ask(self, code=CODE, public=PUBLIC):
        return self.flow.received(f"LINK n {public} {core.sign_link(code, 'n', public)}")

    def refused(self):
        self.assertIsNone(self.phone)
        self.assertEqual("REFUSED n", self.sent[-1])

    def test_links_a_phone_that_has_seen_the_code(self):
        self.ask()
        self.assertEqual((PUBLIC, KEY), self.phone)
        self.assertEqual([f"LINKED n {core.sign_linked(CODE, 'n', PUBLIC)}"], self.sent)

    def test_the_code_works_once(self):
        self.ask()
        self.phone = None
        self.ask()
        self.refused()

    def test_not_with_another_code(self):
        self.ask(code="ABCDEFGHJKLMNPQS")
        self.refused()

    def test_not_without_a_code_on_the_screen(self):
        self.code = None
        self.ask()
        self.refused()

    def test_not_while_locked(self):
        self.locked = True
        self.ask()
        self.refused()

    def test_nobody_can_swap_the_key_on_the_way(self):
        other = p256_point(2)
        self.flow.received(f"LINK n {other} {core.sign_link(CODE, 'n', PUBLIC)}")
        self.refused()

    def test_not_with_a_key_that_is_none(self):
        self.ask(public=PUBLIC[:-1] + "8")
        self.refused()

    def test_not_if_it_cannot_be_saved(self):
        self.saves = False
        self.ask()
        self.refused()


def p256_point(times):
    point = None
    for _ in range(times):
        point = p256._add(point, p256.G)
    return "04%064x%064x" % point


if __name__ == "__main__":
    unittest.main()
