import os
import stat
import sys
import tempfile
import unittest

sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), ".."))
import unlatch


class FilesTest(unittest.TestCase):
    def setUp(self):
        folder = tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        before = unlatch.CODE_FILE, unlatch.PHONE_FILE
        self.addCleanup(lambda: (setattr(unlatch, "CODE_FILE", before[0]), setattr(unlatch, "PHONE_FILE", before[1])))
        unlatch.CODE_FILE = os.path.join(folder.name, "run", "link-code")
        unlatch.PHONE_FILE = os.path.join(folder.name, "config", "phone.json")

    def link(self):
        return unlatch.link_phone("My phone", "AA:BB:CC:DD:EE:01", "04ab", bytes(32))

    def assert_private(self, path):
        self.assertEqual(0o600, stat.S_IMODE(os.stat(path).st_mode))
        self.assertEqual(0o700, stat.S_IMODE(os.stat(os.path.dirname(path)).st_mode))

    def test_a_code_is_there_until_it_is_forgotten(self):
        self.assertIsNone(unlatch.read_code())
        code = unlatch.new_code()
        self.assertEqual(code, unlatch.read_code())
        self.assert_private(unlatch.CODE_FILE)
        unlatch.forget_code()
        self.assertIsNone(unlatch.read_code())
        unlatch.forget_code()

    def test_an_old_code_is_not_used(self):
        unlatch.new_code()
        written = os.stat(unlatch.CODE_FILE).st_mtime
        for age in (unlatch.CODE_SECONDS + 5, -60):
            os.utime(unlatch.CODE_FILE, (written - age, written - age))
            self.assertIsNone(unlatch.read_code(), age)

    def test_linking_uses_the_code_up(self):
        unlatch.new_code()
        self.assertTrue(self.link())
        self.assertIsNone(unlatch.read_code())
        self.assertEqual(
            {"name": "My phone", "address": "AA:BB:CC:DD:EE:01", "public": "04ab", "reply": "00" * 32}, unlatch.read_phone()
        )
        self.assert_private(unlatch.PHONE_FILE)

    def test_a_removed_phone_is_gone(self):
        self.link()
        unlatch.remove_phone()
        self.assertIsNone(unlatch.read_phone())

    def test_a_damaged_file_is_no_phone(self):
        self.link()
        for text in ("", "[]", "null", "{}", '{"name": "a", "address": "b", "public": "c", "reply": "00"}', '{"name": 1, "address": "b", "public": "c", "reply": "00"}'):
            with open(unlatch.PHONE_FILE, "w") as file:
                file.write(text)
            self.assertIsNone(unlatch.read_phone(), text)


if __name__ == "__main__":
    unittest.main()
